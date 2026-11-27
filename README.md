# Microservicios de restaurante

Implementación de la guía de laboratorio con Java 21 y Maven. Cada microservicio es una aplicación independiente y administra su propia base de datos. El POM de la raíz compila los tres microservicios, Eureka Server y el API Gateway.

| Servicio | Puerto dev | Puerto prod | Base de datos dev | Ruta REST |
| --- | --- | --- | --- | --- |
| Cliente | 8081 | 9081 | bd_cliente_restaurante | /api/clientes |
| Plato | 8082 | 9082 | bd_plato_restaurante | /api/platos |
| Pedido | 8083 | 9083 | bd_pedido_restaurante | /api/pedidos |

## Pasos implementados

1. Se verificaron las tres bases ya creadas en MySQL de XAMPP.
2. Se conservaron los tres proyectos existentes y se añadió el agregador Maven `microservicios-restaurante` en la raíz.
3. Las clases de arranque están en `com.tecsup`; las capas se encuentran en `controller`, `dto`, `exception`, `model`, `repository` y `services`.
4. Se reemplazaron los archivos properties por YAML, corrigiendo la URL de pedidos.
5. Clientes: entidad, DTO validado, repositorio, servicio, controlador CRUD y excepciones 400/404.
6. Platos: las mismas capas, con precio positivo y estado predeterminado A.
7. Pedidos: cabecera y detalles relacionados, DTOs con validación anidada, CRUD y eliminación de detalles huérfanos al actualizar. El servidor calcula el total sumando cantidad × precio; no se envía el total en la solicitud. PUT reemplaza todos los detalles.
8. Los tres servicios tienen perfiles dev y prod. Dev es el predeterminado y usa las bases existentes del paso 1. Para usar los nombres alternativos del paso 8, crea esos esquemas y configura DB_URL por servicio.

## Ejecutar

Requisitos: JDK 21, Maven y MySQL de XAMPP encendido en el puerto 3306. En Windows configura JAVA_HOME si todavía no existe:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12.1'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn test
```

Inicia Eureka Server, luego los tres microservicios y por último el API Gateway. Ejecuta cada comando en una terminal desde la raíz.

```powershell
mvn -f eureka-server/pom.xml spring-boot:run
mvn -f microservicios-cliente/pom.xml spring-boot:run
mvn -f microservicios-plato/pom.xml spring-boot:run
mvn -f microservicios-pedido/pom.xml spring-boot:run
mvn -f gateway-service/pom.xml spring-boot:run
```

Abre el [panel de Eureka](http://localhost:8761/) y revisa **Instances currently registered with Eureka**. Con el perfil `dev` deben aparecer `CLIENTE-SERVICE` (8081), `PLATO-SERVICE` (8082) y `PEDIDO-SERVICE` (8083), cada uno con estado `UP`.

Los microservicios se registran automáticamente con el nombre indicado en `spring.application.name`. El Gateway consulta Eureka para resolver esos nombres y recibe las peticiones en `http://localhost:8080`. Si Eureka se ejecuta en otro host o puerto, define `EUREKA_URL` en los microservicios y en el Gateway con la URL del registro, incluida la ruta `/eureka/`.

| Ruta pública del Gateway | Servicio descubierto en Eureka |
| --- | --- |
| `/api/clientes` y `/api/clientes/{id}` | `cliente-service` |
| `/api/platos` y `/api/platos/{id}` | `plato-service` |
| `/api/pedidos` y `/api/pedidos/{id}` | `pedido-service` |

Dev usa root con contraseña vacía, como la guía. Puedes configurar DB_URL, DB_USERNAME, DB_PASSWORD y SERVER_PORT mediante variables de entorno. Hibernate crea/actualiza las tablas al iniciar en dev.

Para prod define DB_URL, DB_USERNAME y DB_PASSWORD y activa SPRING_PROFILES_ACTIVE=prod. Las tablas deben existir: prod usa `ddl-auto: validate` y no modifica automáticamente el esquema. Los puertos son 9081, 9082 y 9083.

## Probar con Postman

Importa `postman/restaurante.postman_collection.json` y ejecuta la colección en orden. Todas las solicitudes usan la variable `gatewayUrl`, cuyo valor predeterminado es `http://localhost:8080`. La colección crea cliente, plato y pedido, guarda sus IDs, comprueba consultas y actualizaciones, verifica errores y elimina los registros de prueba.

Cada API ofrece GET y POST en su ruta base, y GET, PUT y DELETE en `/{id}`. POST devuelve 201, datos inválidos 400 y un ID inexistente 404. Clientes requiere estado A o I; platos permite omitirlo. Pedidos permite RECIBIDO, EN_PREPARACION, LISTO, ENTREGADO y CANCELADO.

Los IDs de cliente y plato en pedidos son referencias lógicas entre bases independientes. El precio del detalle lo proporciona el consumidor. La colección encadena los IDs obtenidos para probar el flujo completo.

### Consultar el cliente de un pedido con OpenFeign

Envía `GET http://localhost:8080/api/pedidos/{id}/cliente`. Pedido lee el `idCliente` asociado y consulta `GET /api/clientes/{idCliente}` mediante OpenFeign. Eureka resuelve el nombre `cliente-service`.

La respuesta normal es `200` e incluye `id`, `nombre`, `apellidos` y `estado`. Si el pedido o su cliente no existe, la respuesta es `404`. En Postman, **Consultar cliente del pedido con OpenFeign** verifica el ID y los datos del cliente actualizado.

### Tolerancia a fallos con Resilience4j

Pedido protege la llamada a Cliente con un Circuit Breaker. El circuito se abre al alcanzar un 50 % de fallos dentro de las últimas cuatro llamadas, con un mínimo de dos. Luego de cinco segundos, permite una llamada de prueba. Si tiene éxito, vuelve a cerrar el circuito. Un cliente inexistente sigue devolviendo `404` y se excluye del cálculo de fallos.

1. Con los servicios activos, consulta `GET http://localhost:8080/api/pedidos/{id}/cliente` para un pedido con cliente existente.
2. Detén Cliente y repite la consulta. El fallback devuelve `200` con el ID ya guardado en Pedido, `disponible: false` y el mensaje `Datos del cliente temporalmente no disponibles`. Comprueba que `GET /api/pedidos/{id}` sigue devolviendo el pedido.
3. Inicia Cliente de nuevo y repite la consulta para recuperar sus datos. En la consola de Pedido se registran las transiciones `CLOSED_TO_OPEN`, `OPEN_TO_HALF_OPEN` y `HALF_OPEN_TO_CLOSED`.

[Captura de las respuestas y las transiciones registradas](evidencias/parte-e-resilience4j.jpg).

`mvn test` ejecuta pruebas HTTP de CRUD, validación y 404 con H2 en memoria, sin alterar MySQL. En pedidos también comprueba el cálculo del total y la serialización de detalles. La colección Postman permite repetir el flujo con MySQL real.
