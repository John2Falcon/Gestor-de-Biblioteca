package mx.biblioteca.model;

import org.apache.solr.client.solrj.beans.Field;
import java.util.List;

/**
 * Modelo de un libro/producto para indexar en Solr.
 * Las anotaciones @Field mapean los campos del schema de Solr.
 */
public class Book {

    @Field("id")
    private String id;

    @Field("titulo")
    private String titulo;

    @Field("autor")
    private String autor;

    @Field("descripcion")
    private String descripcion;

    @Field("categoria")
    private String categoria;

    @Field("anio")
    private Integer anio;

    @Field("precio")
    private Double precio;

    @Field("editorial")
    private String editorial;

    @Field("isbn")
    private String isbn;

    // --- Constructores ---

    public Book() {}

    public Book(String id, String titulo, String autor, String descripcion,
                String categoria, int anio, double precio, String editorial, String isbn) {
        this.id          = id;
        this.titulo      = titulo;
        this.autor       = autor;
        this.descripcion = descripcion;
        this.categoria   = categoria;
        this.anio        = anio;
        this.precio      = precio;
        this.editorial   = editorial;
        this.isbn        = isbn;
    }

    // --- Getters y Setters ---

    public String getId()                  { return id; }
    public void   setId(String id)         { this.id = id; }

    public String getTitulo()              { return titulo; }
    public void   setTitulo(String t)      { this.titulo = t; }

    public String getAutor()               { return autor; }
    public void   setAutor(String a)       { this.autor = a; }

    public String getDescripcion()         { return descripcion; }
    public void   setDescripcion(String d) { this.descripcion = d; }

    public String getCategoria()           { return categoria; }
    public void   setCategoria(String c)   { this.categoria = c; }

    public Integer getAnio()               { return anio; }
    public void    setAnio(Integer a)      { this.anio = a; }

    public Double getPrecio()              { return precio; }
    public void   setPrecio(Double p)      { this.precio = p; }

    public String getEditorial()           { return editorial; }
    public void   setEditorial(String e)   { this.editorial = e; }

    public String getIsbn()                { return isbn; }
    public void   setIsbn(String i)        { this.isbn = i; }

    @Override
    public String toString() {
        return String.format("[%s] %s — %s (%d) $%.2f", id, titulo, autor, anio, precio);
    }
}
