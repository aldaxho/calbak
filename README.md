# PagoFacil Callback Service

Microservicio HTTP simple en Java 17 para recibir callbacks de PagoFacil detras de Caddy o Nginx.

Endpoint publico esperado:

```text
https://tecnomail.duckdns.org/callback/pagofacil
```

El servicio escucha internamente en `8080` por defecto.

## Requisitos

- Java 17
- Maven
- PostgreSQL
- Docker, opcional para despliegue

## Variables de entorno

```env
CALLBACK_PORT=8080
DB_HOST=localhost
DB_PORT=5432
DB_NAME=mi_base
DB_USER=mi_usuario
DB_PASS=mi_password
```

## Compilar

```bash
mvn clean package
```

El JAR ejecutable queda en:

```text
target/pagofacil-callback-1.0.0.jar
```

## Correr local

```bash
java -jar target/pagofacil-callback-1.0.0.jar
```

En PowerShell:

```powershell
$env:CALLBACK_PORT="8080"
$env:DB_HOST="localhost"
$env:DB_PORT="5432"
$env:DB_NAME="mi_base"
$env:DB_USER="mi_usuario"
$env:DB_PASS="mi_password"
java -jar target/pagofacil-callback-1.0.0.jar
```

## Correr con Docker

Construir imagen:

```bash
docker build -t pagofacil-callback .
```

Ejecutar:

```bash
docker run --rm -p 8080:8080 --env-file .env pagofacil-callback
```

Si PostgreSQL corre en el host de Docker, usa el host adecuado segun tu sistema. En Linux puede ser la IP del host o una red Docker compartida.

## Tabla de auditoria

Al iniciar, el servicio crea si no existe:

```sql
CREATE TABLE IF NOT EXISTS pagofacil_callbacks (
    id SERIAL PRIMARY KEY,
    transaccion VARCHAR(100),
    estado VARCHAR(100),
    mensaje TEXT,
    payload TEXT NOT NULL,
    procesado BOOLEAN DEFAULT FALSE,
    creado_en TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
```

## Endpoints

### Verificar servicio

```http
GET /callback/pagofacil
```

Respuesta:

```text
Callback PagoFacil activo
```

### Recibir callback

```http
POST /callback/pagofacil
Content-Type: application/json
```

Ejemplo:

```bash
curl -i -X POST http://localhost:8080/callback/pagofacil \
  -H "Content-Type: application/json" \
  -d '{"pagofacilTransactionId":"10131763","estado":"pagado","mensaje":"OK"}'
```

Respuesta esperada:

```text
OK
```

El servicio guarda el payload completo en `pagofacil_callbacks`. Si el estado indica pago confirmado, ejecuta:

```sql
UPDATE notas_venta nv
SET estado = 'pagada'
FROM pagos p
WHERE p.nota_venta_id = nv.id
  AND p.id_transaccion_externa = ?
```

Campos aceptados para transaccion:

- `pagofacilTransactionId`
- `transactionId`
- `transaction_id`
- `idTransaction`

Campos aceptados para estado:

- `status`
- `state`
- `estado`
- `transactionStatus`

Campos aceptados para mensaje:

- `message`
- `mensaje`
- `detail`
- `error`

Se considera pago confirmado si el estado contiene `pagad`, `aprob`, `confirm`, `complet`, `success`, o si es exactamente `1`.

### Listar callbacks pendientes

```http
GET /callback/pagofacil/pendientes
```

Ejemplo:

```bash
curl http://localhost:8080/callback/pagofacil/pendientes
```

Respuesta:

```json
[
  {
    "id": 1,
    "transaccion": "10131763",
    "estado": "pagado",
    "mensaje": "OK",
    "payload": "{\"pagofacilTransactionId\":\"10131763\",\"estado\":\"pagado\",\"mensaje\":\"OK\"}",
    "creadoEn": "2026-06-18T10:15:30"
  }
]
```

### Marcar callback como procesado

```http
POST /callback/pagofacil/pendientes/{id}/procesado
```

Ejemplo:

```bash
curl -i -X POST http://localhost:8080/callback/pagofacil/pendientes/1/procesado
```

Respuesta:

```text
OK
```

## Reverse proxy con Caddy

Ejemplo de Caddyfile:

```caddyfile
tecnomail.duckdns.org {
    reverse_proxy localhost:8080
}
```
