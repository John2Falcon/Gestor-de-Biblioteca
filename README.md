# Gestor de Biblioteca — NetBeans + Apache Solr

## Estructura del proyecto

```
BibliotecaSolr/
├── pom.xml
└── src/main/
    ├── java/mx/biblioteca/
    │   ├── model/
    │   │   └── Book.java              ← Modelo con anotaciones SolrJ
    │   ├── service/
    │   │   └── SolrService.java       ← Toda la lógica Solr (índice, búsqueda, facetas)
    │   └── ui/
    │       └── LibraryApp.java        ← Interfaz Swing principal
    └── resources/
        └── solr-schema-notas.xml      ← Instrucciones de schema
```

## Requisitos

- Java 11 o superior
- Apache Solr 8.x o 9.x instalado y corriendo
- NetBeans 12+ con soporte Maven (o cualquier IDE Maven)

---

## Paso 1 — Iniciar Solr

```bash
# En el directorio de instalación de Solr:
bin/solr start

# Verificar: abrir http://localhost:8983/solr/
```

## Paso 2 — Crear el core "biblioteca"

```bash
bin/solr create -c biblioteca
```

## Paso 3 — Configurar el schema

Opción A (recomendada) — API REST:
```bash
BASE="http://localhost:8983/solr/biblioteca/schema"

curl -X POST "$BASE" -H 'Content-type:application/json' -d '{
  "add-field": [
    {"name":"titulo",      "type":"text_es", "stored":true, "indexed":true},
    {"name":"autor",       "type":"text_es", "stored":true, "indexed":true},
    {"name":"descripcion", "type":"text_es", "stored":true, "indexed":true},
    {"name":"categoria",   "type":"string",  "stored":true, "indexed":true},
    {"name":"editorial",   "type":"string",  "stored":true, "indexed":true},
    {"name":"isbn",        "type":"string",  "stored":true, "indexed":true},
    {"name":"anio",        "type":"pint",    "stored":true, "indexed":true},
    {"name":"precio",      "type":"pdouble", "stored":true, "indexed":true},
    {"name":"titulo_sort", "type":"string",  "stored":false,"indexed":true},
    {"name":"autor_sort",  "type":"string",  "stored":false,"indexed":true}
  ]
}'

curl -X POST "$BASE" -H 'Content-type:application/json' -d '{
  "add-copy-field": [
    {"source":"titulo", "dest":"titulo_sort"},
    {"source":"autor",  "dest":"autor_sort"}
  ]
}'
```

Opción B — Editar manualmente `$SOLR_HOME/server/solr/biblioteca/conf/managed-schema`
(ver notas en `solr-schema-notas.xml`).

## Paso 4 — Abrir en NetBeans

1. Archivo → Abrir proyecto → seleccionar la carpeta `BibliotecaSolr`
2. NetBeans detecta el `pom.xml` automáticamente
3. Clic derecho en el proyecto → "Construir con dependencias" (descarga SolrJ)
4. Ejecutar `LibraryApp.java`

---

## Funcionalidades implementadas

| Función | Estado |
|---------|--------|
| Búsqueda full-text (título, autor, descripción) | ✅ |
| Pesos por campo (título > autor > descripción) | ✅ |
| Facetas por categoría | ✅ |
| Facetas por rango de año | ✅ |
| Facetas por rango de precio | ✅ |
| Filtros combinables (AND entre facetas) | ✅ |
| Ordenamiento por título, autor, año, precio | ✅ |
| Paginación | ✅ |
| Highlighting (fragmentos resaltados) | ✅ |
| Agregar libros desde la UI | ✅ |
| Eliminar libros | ✅ |
| Carga de datos de demostración | ✅ |
| Look-and-feel moderno (FlatLaf) | ✅ |

## Personalizar la URL de Solr

En `SolrService.java`, línea 27:
```java
private static final String SOLR_URL  = "http://localhost:8983/solr";
private static final String CORE_NAME = "biblioteca";
```

## Extender el proyecto

- **Importar CSV/Excel**: agregar `Apache POI` en pom.xml e iterar filas para llamar `solrService.indexBook()`
- **Exportar resultados**: serializar `currentBooks` a CSV o JSON
- **Autocompletado**: usar el componente Suggest de Solr (`/suggest`)
- **Búsqueda por similitud** (More Like This): `SolrQuery.setMoreLikeThis(true)`
- **Tema oscuro**: cambiar `FlatLightLaf.setup()` por `FlatDarkLaf.setup()`
