package mx.biblioteca.ui;

import com.formdev.flatlaf.FlatLightLaf;
import mx.biblioteca.model.Book;
import mx.biblioteca.service.SolrService;
import mx.biblioteca.service.SolrService.SearchResult;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;

/**
 * Interfaz principal del Gestor de Biblioteca con Solr.
 *
 * Estructura de la ventana:
 *   ┌─────────────────────────────────────────────┐
 *   │  Barra de búsqueda + botones                │
 *   ├──────────────┬──────────────────────────────┤
 *   │  Panel de    │  Tabla de resultados         │
 *   │  facetas     │  (título, autor, cat, año,   │
 *   │  (izq.)      │   precio)                    │
 *   │              ├──────────────────────────────┤
 *   │              │  Detalle / Highlighting       │
 *   └──────────────┴──────────────────────────────┘
 */
public class LibraryApp extends JFrame {

    // -------- Servicios --------
    private final SolrService solrService = new SolrService();

    // -------- Búsqueda --------
    private JTextField    searchField;
    private JComboBox<String> sortCombo;
    private JCheckBox     sortAscCheck;

    // -------- Filtros --------
    private JPanel        facetCategoriaPanel;
    private JTextField    anioMinField, anioMaxField;
    private JTextField    precioMinField, precioMaxField;
    private String        selectedCategoria = null;

    // -------- Resultados --------
    private JTable        resultsTable;
    private DefaultTableModel tableModel;
    private JLabel        statusLabel;
    private JTextArea     detailArea;

    // -------- Paginación --------
    private int  currentPage = 0;
    private final int PAGE_SIZE = 20;
    private long totalFound = 0;

    private List<Book> currentBooks = new ArrayList<>();

    // ================================================================
    //  Constructor
    // ================================================================

    public LibraryApp() {
        super("Gestor de Biblioteca — Apache Solr");
        initUI();
        cargarDatosDemostracion();
    }

    // ================================================================
    //  Construcción de la UI
    // ================================================================

    private void initUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1100, 700);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(0, 0));

        add(buildTopBar(),    BorderLayout.NORTH);
        add(buildCenter(),    BorderLayout.CENTER);
        add(buildStatusBar(), BorderLayout.SOUTH);
    }

    // --- Barra superior ---

    private JPanel buildTopBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 8));
        bar.setBorder(new MatteBorder(0, 0, 1, 0, Color.LIGHT_GRAY));

        searchField = new JTextField(30);
        searchField.setToolTipText("Buscar en título, autor o descripción");
        searchField.addActionListener(e -> resetAndSearch());

        JButton searchBtn = new JButton("Buscar");
        searchBtn.addActionListener(e -> resetAndSearch());

        JButton addBtn = new JButton("+ Agregar libro");
        addBtn.addActionListener(e -> showAddDialog());

        JButton clearBtn = new JButton("Limpiar filtros");
        clearBtn.addActionListener(e -> clearFilters());

        sortCombo = new JComboBox<>(new String[]{
            "Relevancia", "Título", "Autor", "Año", "Precio"
        });

        sortAscCheck = new JCheckBox("Asc", true);

        bar.add(new JLabel("Buscar:"));
        bar.add(searchField);
        bar.add(searchBtn);
        bar.add(new JSeparator(SwingConstants.VERTICAL));
        bar.add(new JLabel("Ordenar:"));
        bar.add(sortCombo);
        bar.add(sortAscCheck);
        bar.add(new JSeparator(SwingConstants.VERTICAL));
        bar.add(addBtn);
        bar.add(clearBtn);

        return bar;
    }

    // --- Centro: facetas + resultados ---

    private JSplitPane buildCenter() {
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                buildFacetPanel(), buildResultsPanel());
        split.setDividerLocation(220);
        split.setDividerSize(4);
        return split;
    }

    // --- Panel de facetas (izquierda) ---

    private JPanel buildFacetPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));
        panel.setPreferredSize(new Dimension(220, 0));

        // Categoría
        panel.add(sectionLabel("Categoría"));
        facetCategoriaPanel = new JPanel();
        facetCategoriaPanel.setLayout(new BoxLayout(facetCategoriaPanel, BoxLayout.Y_AXIS));
        JScrollPane catScroll = new JScrollPane(facetCategoriaPanel);
        catScroll.setPreferredSize(new Dimension(200, 160));
        catScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 160));
        catScroll.setBorder(new LineBorder(Color.LIGHT_GRAY));
        panel.add(catScroll);
        panel.add(Box.createVerticalStrut(12));

        // Rango de año
        panel.add(sectionLabel("Año"));
        JPanel anioRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        anioMinField = new JTextField("", 5);
        anioMaxField = new JTextField("", 5);
        anioRow.add(new JLabel("De:")); anioRow.add(anioMinField);
        anioRow.add(new JLabel("A:"));  anioRow.add(anioMaxField);
        panel.add(anioRow);
        panel.add(Box.createVerticalStrut(12));

        // Rango de precio
        panel.add(sectionLabel("Precio ($)"));
        JPanel precioRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        precioMinField = new JTextField("", 5);
        precioMaxField = new JTextField("", 5);
        precioRow.add(new JLabel("De:")); precioRow.add(precioMinField);
        precioRow.add(new JLabel("A:"));  precioRow.add(precioMaxField);
        panel.add(precioRow);
        panel.add(Box.createVerticalStrut(12));

        JButton applyBtn = new JButton("Aplicar filtros");
        applyBtn.setAlignmentX(Component.CENTER_ALIGNMENT);
        applyBtn.addActionListener(e -> resetAndSearch());
        panel.add(applyBtn);
        panel.add(Box.createVerticalGlue());

        return panel;
    }

    // --- Panel de resultados (derecha) ---

    private JPanel buildResultsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 4));
        panel.setBorder(new EmptyBorder(8, 4, 8, 8));

        // Tabla
        String[] cols = {"Título", "Autor", "Categoría", "Año", "Precio", "Editorial"};
        tableModel = new DefaultTableModel(cols, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
        resultsTable = new JTable(tableModel);
        resultsTable.setRowHeight(24);
        resultsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        resultsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) mostrarDetalle();
        });

        // Anchos de columnas
        resultsTable.getColumnModel().getColumn(0).setPreferredWidth(250);
        resultsTable.getColumnModel().getColumn(1).setPreferredWidth(150);
        resultsTable.getColumnModel().getColumn(2).setPreferredWidth(110);
        resultsTable.getColumnModel().getColumn(3).setPreferredWidth(55);
        resultsTable.getColumnModel().getColumn(4).setPreferredWidth(70);
        resultsTable.getColumnModel().getColumn(5).setPreferredWidth(120);

        // Menú contextual
        JPopupMenu popup = new JPopupMenu();
        JMenuItem deleteItem = new JMenuItem("Eliminar libro");
        deleteItem.addActionListener(e -> eliminarSeleccionado());
        popup.add(deleteItem);
        resultsTable.setComponentPopupMenu(popup);

        JScrollPane tableScroll = new JScrollPane(resultsTable);

        // Área de detalle / fragmentos resaltados
        detailArea = new JTextArea(4, 40);
        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        detailArea.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        JScrollPane detailScroll = new JScrollPane(detailArea);
        detailScroll.setBorder(new TitledBorder("Detalle"));

        // Paginación
        JPanel pagePanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 2));
        JButton prevBtn = new JButton("◀ Anterior");
        JButton nextBtn = new JButton("Siguiente ▶");
        prevBtn.addActionListener(e -> { if (currentPage > 0) { currentPage--; ejecutarBusqueda(); } });
        nextBtn.addActionListener(e -> {
            if ((long)(currentPage + 1) * PAGE_SIZE < totalFound) {
                currentPage++;
                ejecutarBusqueda();
            }
        });
        pagePanel.add(prevBtn);
        pagePanel.add(nextBtn);

        JSplitPane vertical = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, detailScroll);
        vertical.setResizeWeight(0.75);
        vertical.setDividerSize(4);

        panel.add(pagePanel, BorderLayout.NORTH);
        panel.add(vertical,  BorderLayout.CENTER);
        return panel;
    }

    private JLabel sectionLabel(String texto) {
        JLabel l = new JLabel(texto);
        l.setFont(l.getFont().deriveFont(Font.BOLD, 12f));
        l.setBorder(new EmptyBorder(4, 0, 2, 0));
        return l;
    }

    private JPanel buildStatusBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBorder(new MatteBorder(1, 0, 0, 0, Color.LIGHT_GRAY));
        statusLabel = new JLabel(" Listo");
        statusLabel.setBorder(new EmptyBorder(3, 8, 3, 8));
        bar.add(statusLabel, BorderLayout.WEST);
        return bar;
    }

    // ================================================================
    //  Lógica de búsqueda
    // ================================================================

    private void resetAndSearch() {
        currentPage = 0;
        ejecutarBusqueda();
    }

    private void ejecutarBusqueda() {
        String texto = searchField.getText().trim();

        // Ordenamiento
        boolean sortAsc = sortAscCheck.isSelected();
        String sortField = switch (sortCombo.getSelectedIndex()) {
        
            case 1 -> "titulo_sort";
            case 2 -> "autor_sort";
            case 3 -> "anio";
            case 4 -> "precio";
            default -> null;
        };

        // Filtros numéricos
        int    anioMin   = parseIntSafe(anioMinField.getText(),   -1);
        int    anioMax   = parseIntSafe(anioMaxField.getText(),   -1);
        double precioMin = parseDoubleSafe(precioMinField.getText(), -1.0);
        double precioMax = parseDoubleSafe(precioMaxField.getText(), -1.0);

        SwingWorker<SearchResult, Void> worker = new SwingWorker<>() {
            @Override
            protected SearchResult doInBackground() throws Exception {
                return solrService.search(
                    texto, selectedCategoria,
                    anioMin, anioMax, precioMin, precioMax,
                    sortField, sortAsc,
                    currentPage * PAGE_SIZE, PAGE_SIZE
                );
            }
            @Override
            protected void done() {
                try {
                    SearchResult result = get();
                    totalFound    = result.getTotalFound();
                    currentBooks  = result.getBooks();
                    actualizarTabla(result);
                    actualizarFacetas(result);
                    statusLabel.setText(String.format(
                        " %d resultado(s) encontrado(s)  —  Página %d de %d",
                        totalFound, currentPage + 1,
                        Math.max(1, (int) Math.ceil((double) totalFound / PAGE_SIZE))
                    ));
                } catch (Exception ex) {
                    statusLabel.setText(" Error: " + ex.getMessage());
                    JOptionPane.showMessageDialog(LibraryApp.this,
                        "Error conectando a Solr:\n" + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        statusLabel.setText(" Buscando...");
        worker.execute();
    }

    private void actualizarTabla(SearchResult result) {
        tableModel.setRowCount(0);
        for (Book b : result.getBooks()) {
            tableModel.addRow(new Object[]{
                b.getTitulo(), b.getAutor(), b.getCategoria(),
                b.getAnio(), String.format("$%.2f", b.getPrecio()),
                b.getEditorial()
            });
        }
    }

    private void actualizarFacetas(SearchResult result) {
        facetCategoriaPanel.removeAll();
        ButtonGroup group = new ButtonGroup();

        // Opción "Todas"
        JRadioButton todas = new JRadioButton("Todas (" + result.getTotalFound() + ")");
        todas.setSelected(selectedCategoria == null);
        todas.addActionListener(e -> { selectedCategoria = null; resetAndSearch(); });
        group.add(todas);
        facetCategoriaPanel.add(todas);

        for (Map.Entry<String, Long> entry : result.getCategoriaFacet().entrySet()) {
            JRadioButton rb = new JRadioButton(entry.getKey() + " (" + entry.getValue() + ")");
            rb.setSelected(entry.getKey().equals(selectedCategoria));
            String cat = entry.getKey();
            rb.addActionListener(e -> { selectedCategoria = cat; resetAndSearch(); });
            group.add(rb);
            facetCategoriaPanel.add(rb);
        }
        facetCategoriaPanel.revalidate();
        facetCategoriaPanel.repaint();
    }

    private void mostrarDetalle() {
        int row = resultsTable.getSelectedRow();
        if (row < 0 || row >= currentBooks.size()) return;
        Book b = currentBooks.get(row);
        detailArea.setText(String.format(
            "Título:      %s\nAutor:       %s\nISBN:        %s\n" +
            "Editorial:   %s\nCategoría:   %s\nAño:         %d\nPrecio:      $%.2f\n\nDescripción:\n%s",
            b.getTitulo(), b.getAutor(), b.getIsbn(),
            b.getEditorial(), b.getCategoria(), b.getAnio(), b.getPrecio(),
            b.getDescripcion()
        ));
    }

    private void eliminarSeleccionado() {
        int row = resultsTable.getSelectedRow();
        if (row < 0 || row >= currentBooks.size()) return;
        Book b = currentBooks.get(row);
        int opt = JOptionPane.showConfirmDialog(this,
            "¿Eliminar \"" + b.getTitulo() + "\"?",
            "Confirmar eliminación", JOptionPane.YES_NO_OPTION);
        if (opt == JOptionPane.YES_OPTION) {
            try {
                solrService.deleteBook(b.getId());
                ejecutarBusqueda();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage());
            }
        }
    }

    private void clearFilters() {
        searchField.setText("");
        anioMinField.setText("");
        anioMaxField.setText("");
        precioMinField.setText("");
        precioMaxField.setText("");
        selectedCategoria = null;
        sortCombo.setSelectedIndex(0);
        sortAscCheck.setSelected(true);
        resetAndSearch();
    }

    // ================================================================
    //  Diálogo: Agregar libro
    // ================================================================

    private void showAddDialog() {
        JDialog dlg = new JDialog(this, "Agregar libro", true);
        dlg.setLayout(new BorderLayout(8, 8));
        dlg.setSize(450, 420);
        dlg.setLocationRelativeTo(this);

        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.setBorder(new EmptyBorder(12, 12, 12, 12));

        JTextField fTitulo      = new JTextField();
        JTextField fAutor       = new JTextField();
        JTextField fCategoria   = new JTextField();
        JTextField fAnio        = new JTextField();
        JTextField fPrecio      = new JTextField();
        JTextField fEditorial   = new JTextField();
        JTextField fIsbn        = new JTextField();
        JTextArea  fDescripcion = new JTextArea(3, 20);
        fDescripcion.setLineWrap(true);

        form.add(new JLabel("Título:"));      form.add(fTitulo);
        form.add(new JLabel("Autor:"));       form.add(fAutor);
        form.add(new JLabel("Categoría:"));   form.add(fCategoria);
        form.add(new JLabel("Año:"));         form.add(fAnio);
        form.add(new JLabel("Precio:"));      form.add(fPrecio);
        form.add(new JLabel("Editorial:"));   form.add(fEditorial);
        form.add(new JLabel("ISBN:"));        form.add(fIsbn);
        form.add(new JLabel("Descripción:")); form.add(new JScrollPane(fDescripcion));

        JButton saveBtn = new JButton("Guardar");
        saveBtn.addActionListener(e -> {
            try {
                Book b = new Book(
                    UUID.randomUUID().toString(),
                    fTitulo.getText().trim(),
                    fAutor.getText().trim(),
                    fDescripcion.getText().trim(),
                    fCategoria.getText().trim(),
                    Integer.parseInt(fAnio.getText().trim()),
                    Double.parseDouble(fPrecio.getText().trim()),
                    fEditorial.getText().trim(),
                    fIsbn.getText().trim()
                );
                solrService.indexBook(b);
                dlg.dispose();
                ejecutarBusqueda();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Error: " + ex.getMessage());
            }
        });

        dlg.add(form, BorderLayout.CENTER);
        dlg.add(saveBtn, BorderLayout.SOUTH);
        dlg.setVisible(true);
    }

    // ================================================================
    //  Datos de demostración
    // ================================================================

    private void cargarDatosDemostracion() {
        SwingWorker<Void, Void> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() throws Exception {
                // Solo carga si el índice está vacío
                SearchResult check = solrService.search("", null, -1, -1, -1, -1, null, true, 0, 1);
                if (check.getTotalFound() > 0) return null;

                List<Book> demos = List.of(
                    new Book("001", "Cien años de soledad", "Gabriel García Márquez",
                        "Saga épica de la familia Buendía en el pueblo imaginario de Macondo durante cien años.",
                        "Novela", 1967, 289.0, "Sudamericana", "978-0307474728"),
                    new Book("002", "El Quijote", "Miguel de Cervantes",
                        "Las aventuras del hidalgo manchego que enloquece leyendo novelas de caballerías.",
                        "Clásico", 1605, 180.0, "Alianza", "978-8420674994"),
                    new Book("003", "Clean Code", "Robert C. Martin",
                        "Guía práctica para escribir código limpio, mantenible y profesional.",
                        "Tecnología", 2008, 650.0, "Prentice Hall", "978-0132350884"),
                    new Book("004", "Design Patterns", "Gang of Four",
                        "Patrones de diseño de software orientado a objetos: creacionales, estructurales y de comportamiento.",
                        "Tecnología", 1994, 780.0, "Addison-Wesley", "978-0201633610"),
                    new Book("005", "1984", "George Orwell",
                        "Distopía sobre un futuro totalitario donde el Gran Hermano controla la sociedad.",
                        "Novela", 1949, 220.0, "Secker & Warburg", "978-0451524935"),
                    new Book("006", "Sapiens", "Yuval Noah Harari",
                        "Historia de la humanidad desde el homo sapiens primitivo hasta el presente.",
                        "Historia", 2011, 420.0, "Harper Collins", "978-0062316097"),
                    new Book("007", "El arte de la guerra", "Sun Tzu",
                        "Tratado militar chino antiguo sobre estrategia y táctica.",
                        "Historia", -500, 150.0, "Alianza", "978-8420659435"),
                    new Book("008", "Refactoring", "Martin Fowler",
                        "Técnicas para mejorar el diseño de código existente sin cambiar su comportamiento externo.",
                        "Tecnología", 1999, 590.0, "Addison-Wesley", "978-0201485677"),
                    new Book("009", "Principito", "Antoine de Saint-Exupéry",
                        "Historia poética de un niño que viaja por distintos planetas y reflexiona sobre el amor.",
                        "Infantil", 1943, 140.0, "Salamandra", "978-8498381498"),
                    new Book("010", "Brevísima historia del tiempo", "Stephen Hawking",
                        "Explicación accesible del universo, el espacio-tiempo y los agujeros negros.",
                        "Ciencia", 2005, 310.0, "Crítica", "978-8484327981")
                );
                solrService.indexBooks(demos);
                return null;
            }
            @Override
            protected void done() {
                ejecutarBusqueda();
            }
        };
        worker.execute();
    }

    // ================================================================
    //  Utilidades
    // ================================================================

    private int parseIntSafe(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private double parseDoubleSafe(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }

    // ================================================================
    //  Main
    // ================================================================

    public static void main(String[] args) {
        // FlatLaf: look-and-feel moderno
        FlatLightLaf.setup();
        // Para tema oscuro usa: FlatDarkLaf.setup();
        SwingUtilities.invokeLater(() -> new LibraryApp().setVisible(true));
    }
}
