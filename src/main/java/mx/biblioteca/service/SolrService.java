package mx.biblioteca.service;

import mx.biblioteca.model.Book;
import org.apache.solr.client.solrj.SolrQuery;
import org.apache.solr.client.solrj.SolrServerException;
import org.apache.solr.client.solrj.impl.HttpSolrClient;
import org.apache.solr.client.solrj.response.FacetField;
import org.apache.solr.client.solrj.response.QueryResponse;
import org.apache.solr.client.solrj.response.RangeFacet;
import org.apache.solr.common.SolrInputDocument;

import java.io.IOException;
import java.util.*;

public class SolrService {

    private static final String SOLR_URL  = "http://localhost:8983/solr";
    private static final String CORE_NAME = "biblioteca";

    private final HttpSolrClient client;

    public SolrService() {
        this.client = new HttpSolrClient.Builder(SOLR_URL + "/" + CORE_NAME).build();
    }

    public void indexBook(Book book) throws SolrServerException, IOException {
        SolrInputDocument doc = new SolrInputDocument();
        doc.addField("id",          book.getId());
        doc.addField("titulo",      book.getTitulo());
        doc.addField("autor",       book.getAutor());
        doc.addField("descripcion", book.getDescripcion());
        doc.addField("categoria",   book.getCategoria());
        doc.addField("anio",        book.getAnio());
        doc.addField("precio",      book.getPrecio());
        doc.addField("editorial",   book.getEditorial());
        doc.addField("isbn",        book.getIsbn());
        client.add(doc);
        client.commit();
    }

    public void indexBooks(List<Book> books) throws SolrServerException, IOException {
        List<SolrInputDocument> docs = new ArrayList<>();
        for (Book b : books) {
            SolrInputDocument doc = new SolrInputDocument();
            doc.addField("id",          b.getId());
            doc.addField("titulo",      b.getTitulo());
            doc.addField("autor",       b.getAutor());
            doc.addField("descripcion", b.getDescripcion());
            doc.addField("categoria",   b.getCategoria());
            doc.addField("anio",        b.getAnio());
            doc.addField("precio",      b.getPrecio());
            doc.addField("editorial",   b.getEditorial());
            doc.addField("isbn",        b.getIsbn());
            docs.add(doc);
        }
        client.add(docs);
        client.commit();
    }

    public void deleteBook(String id) throws SolrServerException, IOException {
        client.deleteById(id);
        client.commit();
    }

    public void deleteAll() throws SolrServerException, IOException {
        client.deleteByQuery("*:*");
        client.commit();
    }

    public SearchResult search(
            String texto,
            String categoria,
            int    anioMin,  int anioMax,
            double precioMin, double precioMax,
            String sortField, boolean sortAsc,
            int start, int rows
    ) throws SolrServerException, IOException {

        SolrQuery query = new SolrQuery();

        if (texto == null || texto.isBlank()) {
            query.setQuery("*:*");
        } else {
            String q = String.format(
                "titulo:(%s)^3 OR autor:(%s)^2 OR descripcion:(%s)^1",
                texto, texto, texto
            );
            query.setQuery(q);
        }

        if (categoria != null && !categoria.isBlank()) {
            query.addFilterQuery("categoria:\"" + categoria + "\"");
        }
        if (anioMin > 0 && anioMax > 0) {
            query.addFilterQuery(String.format("anio:[%d TO %d]", anioMin, anioMax));
        } else if (anioMin > 0) {
            query.addFilterQuery(String.format("anio:[%d TO *]", anioMin));
        } else if (anioMax > 0) {
            query.addFilterQuery(String.format("anio:[* TO %d]", anioMax));
        }
        if (precioMin >= 0 && precioMax >= 0) {
            query.addFilterQuery(String.format("precio:[%.2f TO %.2f]", precioMin, precioMax));
        } else if (precioMin >= 0) {
            query.addFilterQuery(String.format("precio:[%.2f TO *]", precioMin));
        } else if (precioMax >= 0) {
            query.addFilterQuery(String.format("precio:[* TO %.2f]", precioMax));
        }

        if (sortField != null && !sortField.isBlank()) {
            query.setSort(sortField, sortAsc ? SolrQuery.ORDER.asc : SolrQuery.ORDER.desc);
        }

        query.setStart(start);
        query.setRows(rows);
        query.setFields("id", "titulo", "autor", "descripcion", "categoria",
                        "anio", "precio", "editorial", "isbn", "score");

        query.setFacet(true);
        query.setFacetMinCount(1);
        query.addFacetField("categoria");

        query.add("facet.range", "anio");
        query.add("f.anio.facet.range.start", "1900");
        query.add("f.anio.facet.range.end",   "2030");
        query.add("f.anio.facet.range.gap",   "10");

        query.add("facet.range", "precio");
        query.add("f.precio.facet.range.start", "0");
        query.add("f.precio.facet.range.end",   "5000");
        query.add("f.precio.facet.range.gap",   "100");

        query.setHighlight(true);
        query.addHighlightField("titulo");
        query.addHighlightField("descripcion");
        query.setHighlightSnippets(1);
        query.setHighlightFragsize(150);
        query.setParam("hl.simple.pre",  "<b>");
        query.setParam("hl.simple.post", "</b>");

        QueryResponse response = client.query(query);
        return buildResult(response, rows);
    }

    private SearchResult buildResult(QueryResponse response, int rows) {
        SearchResult result = new SearchResult();
        result.setTotalFound(response.getResults().getNumFound());

        List<Book> books = new ArrayList<>();
        for (var doc : response.getResults()) {
            Book b = new Book();
            b.setId(         getString(doc, "id"));
            b.setTitulo(     getString(doc, "titulo"));
            b.setAutor(      getString(doc, "autor"));
            b.setDescripcion(getString(doc, "descripcion"));
            b.setCategoria(  getString(doc, "categoria"));
            b.setAnio(       getInt(doc,    "anio"));
            b.setPrecio(     getDouble(doc, "precio"));
            b.setEditorial(  getString(doc, "editorial"));
            b.setIsbn(       getString(doc, "isbn"));
            books.add(b);
        }
        result.setBooks(books);

        FacetField catFacet = response.getFacetField("categoria");
        if (catFacet != null && catFacet.getValues() != null) {
            Map<String, Long> cats = new LinkedHashMap<>();
            for (FacetField.Count c : catFacet.getValues()) {
                cats.put(c.getName(), c.getCount());
            }
            result.setCategoriaFacet(cats);
        }

        // Facetas de rango — compatible con Solr 9/10
        List<RangeFacet> rangeFacets = response.getFacetRanges();
        if (rangeFacets != null) {
            for (RangeFacet rangeFacet : rangeFacets) {
                Map<String, Long> map = new LinkedHashMap<>();
                for (Object o : rangeFacet.getCounts()) {
                    RangeFacet.Count cnt = (RangeFacet.Count) o;
                    map.put(cnt.getValue(), (long) cnt.getCount());
                }
                if ("anio".equals(rangeFacet.getName())) {
                    result.setAnioFacet(map);
                } else if ("precio".equals(rangeFacet.getName())) {
                    result.setPrecioFacet(map);
                }
            }
        }

        result.setHighlighting(response.getHighlighting());
        return result;
    }

    private String getString(org.apache.solr.common.SolrDocument doc, String field) {
        Object v = doc.getFieldValue(field);
        return v != null ? v.toString() : "";
    }

    private Integer getInt(org.apache.solr.common.SolrDocument doc, String field) {
        Object v = doc.getFieldValue(field);
        if (v == null) return 0;
        if (v instanceof Integer) return (Integer) v;
        try { return Integer.parseInt(v.toString()); } catch (Exception e) { return 0; }
    }

    private Double getDouble(org.apache.solr.common.SolrDocument doc, String field) {
        Object v = doc.getFieldValue(field);
        if (v == null) return 0.0;
        if (v instanceof Double) return (Double) v;
        if (v instanceof Float)  return ((Float) v).doubleValue();
        try { return Double.parseDouble(v.toString()); } catch (Exception e) { return 0.0; }
    }

    public void close() {
        try { client.close(); } catch (IOException ignored) {}
    }

    public static class SearchResult {
        private long              totalFound;
        private List<Book>        books          = new ArrayList<>();
        private Map<String, Long> categoriaFacet = new LinkedHashMap<>();
        private Map<String, Long> anioFacet      = new LinkedHashMap<>();
        private Map<String, Long> precioFacet    = new LinkedHashMap<>();
        private Map<String, Map<String, List<String>>> highlighting = new HashMap<>();

        public long              getTotalFound()                         { return totalFound; }
        public void              setTotalFound(long t)                  { this.totalFound = t; }
        public List<Book>        getBooks()                             { return books; }
        public void              setBooks(List<Book> b)                 { this.books = b; }
        public Map<String, Long> getCategoriaFacet()                    { return categoriaFacet; }
        public void              setCategoriaFacet(Map<String, Long> m) { this.categoriaFacet = m; }
        public Map<String, Long> getAnioFacet()                         { return anioFacet; }
        public void              setAnioFacet(Map<String, Long> m)      { this.anioFacet = m; }
        public Map<String, Long> getPrecioFacet()                       { return precioFacet; }
        public void              setPrecioFacet(Map<String, Long> m)    { this.precioFacet = m; }
        public Map<String, Map<String, List<String>>> getHighlighting() { return highlighting; }
        public void setHighlighting(Map<String, Map<String, List<String>>> h) { this.highlighting = h; }
    }
}
