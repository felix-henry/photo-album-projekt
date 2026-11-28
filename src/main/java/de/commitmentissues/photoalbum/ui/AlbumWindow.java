package de.commitmentissues.photoalbum.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.WindowConstants;

import de.commitmentissues.photoalbum.application.AlbumDetails;
import de.commitmentissues.photoalbum.application.PhotoRemoval;
import de.commitmentissues.photoalbum.application.PhotoSummary;
import de.commitmentissues.photoalbum.application.Result;

/**
 * Albumansicht (FA-08) mit „Foto hinzufügen“ (UC-01), „Texte bearbeiten“ (FA-10), „Tags bearbeiten“ (FA-12),
 * einem Tag-Filter mit Trefferzahl (FA-13) und „Foto entfernen“ (FA-09). Zeigt die Fotos einzeln in Anzeigegröße mit Titel und Beschreibung; die Bilder kommen über den
 * Bildpuffer (NFA-03, ARCHITECTURE, Abschnitt 5). Enthält keine Geschäftsregeln: Sie zeigt nur an, was die
 * Use Cases zurückmelden. Fehlermeldungen erscheinen rot, Erfolgsmeldungen in normaler Schrift.
 */
class AlbumWindow extends JDialog {

    static final int IMAGE_WIDTH = 640;
    static final int IMAGE_HEIGHT = 420;
    private static final Color ERROR_COLOR = new Color(0xB00020);

    private final UUID albumId;
    private final UseCases useCases;
    private final ImageBuffer buffer;
    private final PhotoFileChooser fileChooser;
    private final JLabel heading = new JLabel();
    private final JLabel message = new JLabel(" ");
    private final JLabel image = new JLabel("", SwingConstants.CENTER);
    private final JLabel photoTitle = new JLabel(" ");
    private final JLabel photoTags = new JLabel(" ");
    private final JTextArea photoDescription = new JTextArea(3, 60);
    private final JLabel counter = new JLabel(" ");
    private final JButton editTextsButton = new JButton("Texte bearbeiten");
    private final JButton editTagsButton = new JButton("Tags bearbeiten");
    private final JTextField filterField = new JTextField(12);
    private final JButton removeButton = new JButton("Foto entfernen");
    private final JButton previousButton = new JButton("Vorheriges Foto");
    private final JButton nextButton = new JButton("Nächstes Foto");
    private List<PhotoSummary> photos = List.of();
    private List<UUID> photoIds = List.of();
    private int current;
    private String filter = "";

    AlbumWindow(Frame owner, AlbumDetails album, UseCases useCases, PhotoFileChooser fileChooser) {
        super(owner, "Album „" + album.name() + "“", true);
        this.albumId = album.id();
        this.useCases = useCases;
        this.fileChooser = fileChooser;
        this.buffer = new ImageBuffer(this::loadImage);

        JButton backButton = new JButton("Zurück zur Albumübersicht");
        backButton.addActionListener(event -> dispose());
        JButton addButton = new JButton("Foto hinzufügen");
        addButton.addActionListener(event -> chooseAndAddPhoto());
        editTextsButton.addActionListener(event -> openTextsDialog());
        editTagsButton.addActionListener(event -> editTags());
        JButton filterButton = new JButton("Filtern");
        filterButton.addActionListener(event -> applyFilter(filterField.getText()));
        filterField.addActionListener(event -> applyFilter(filterField.getText()));
        JButton clearFilterButton = new JButton("Alle Fotos");
        clearFilterButton.addActionListener(event -> {
            filterField.setText("");
            applyFilter("");
        });
        removeButton.addActionListener(event -> removeCurrentPhoto());
        previousButton.addActionListener(event -> showPhoto(current - 1));
        nextButton.addActionListener(event -> showPhoto(current + 1));
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, heading.getFont().getSize2D() + 4f));
        image.setPreferredSize(new Dimension(IMAGE_WIDTH, IMAGE_HEIGHT));
        photoTitle.setFont(photoTitle.getFont().deriveFont(Font.BOLD));
        photoTitle.putClientProperty("html.disable", Boolean.TRUE);
        photoTags.putClientProperty("html.disable", Boolean.TRUE);
        photoDescription.setEditable(false);
        photoDescription.setLineWrap(true);
        photoDescription.setWrapStyleWord(true);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(backButton);
        buttons.add(addButton);
        buttons.add(editTextsButton);
        buttons.add(editTagsButton);
        buttons.add(removeButton);
        buttons.add(new JLabel("Tag-Filter:"));
        buttons.add(filterField);
        buttons.add(filterButton);
        buttons.add(clearFilterButton);

        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.add(heading, BorderLayout.NORTH);
        header.add(buttons, BorderLayout.CENTER);
        header.add(message, BorderLayout.SOUTH);

        JPanel texts = new JPanel(new BorderLayout(0, 4));
        JPanel titleAndTags = new JPanel(new BorderLayout(0, 2));
        titleAndTags.add(photoTitle, BorderLayout.NORTH);
        titleAndTags.add(photoTags, BorderLayout.SOUTH);
        texts.add(titleAndTags, BorderLayout.NORTH);
        JScrollPane descriptionScroll = new JScrollPane(photoDescription);
        descriptionScroll.setBorder(BorderFactory.createEmptyBorder());
        descriptionScroll.setOpaque(false);
        descriptionScroll.getViewport().setOpaque(false);
        photoDescription.setOpaque(false);
        texts.add(descriptionScroll, BorderLayout.CENTER);

        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.CENTER));
        navigation.add(previousButton);
        navigation.add(counter);
        navigation.add(nextButton);

        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.add(texts, BorderLayout.CENTER);
        bottom.add(navigation, BorderLayout.SOUTH);

        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        content.add(header, BorderLayout.NORTH);
        content.add(image, BorderLayout.CENTER);
        content.add(bottom, BorderLayout.SOUTH);

        setContentPane(content);
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        pack();
        setLocationRelativeTo(owner);
        showAlbum(album, 0);
    }

    private void showAlbum(AlbumDetails album, int index) {
        photos = album.photos();
        photoIds = photos.stream().map(PhotoSummary::id).toList();
        heading.setText("Album „" + album.name() + "“ – " + (filter.isBlank()
                ? photoCount(photoIds.size())
                : hitCount(photoIds.size()) + " für den Tag „" + filter.strip() + "“"));
        editTextsButton.setEnabled(!photos.isEmpty());
        editTagsButton.setEnabled(!photos.isEmpty());
        removeButton.setEnabled(!photos.isEmpty());
        if (photos.isEmpty()) {
            image.setIcon(null);
            image.setText(filter.isBlank() ? "Dieses Album enthält noch keine Fotos." : "Kein Foto hat diesen Tag.");
            photoTitle.setText(" ");
            photoTags.setText(" ");
            photoDescription.setText("");
            counter.setText(" ");
            previousButton.setEnabled(false);
            nextButton.setEnabled(false);
            return;
        }
        showPhoto(index);
    }

    private void showPhoto(int index) {
        current = index;
        message.setText(" ");
        counter.setText("Foto " + (index + 1) + " von " + photoIds.size());
        previousButton.setEnabled(index > 0);
        nextButton.setEnabled(index < photoIds.size() - 1);
        showTexts(photos.get(index));

        Result<BufferedImage> result = buffer.show(photoIds, index);
        if (result.isSuccess()) {
            image.setText(null);
            image.setIcon(new ImageIcon(result.getValue()));
        } else {
            image.setIcon(null);
            image.setText(result.getMessage());
        }

        List<UUID> shownIds = photoIds;
        SwingUtilities.invokeLater(() -> {
            if (current == index && photoIds == shownIds) {
                buffer.preloadNeighbours(shownIds, index);
            }
        });
    }

    private void showTexts(PhotoSummary photo) {
        photoTitle.setText(photo.title().isEmpty() ? "(kein Titel)" : photo.title());
        photoDescription.setText(photo.description().isEmpty() ? "(keine Beschreibung)" : photo.description());
        photoTags.setText(photo.tags().isEmpty() ? "Tags: (keine)" : "Tags: " + String.join(", ", photo.tags()));
        photoDescription.setCaretPosition(0);
    }

    private void chooseAndAddPhoto() {
        Optional<Path> file = fileChooser.choose(this);
        if (file.isEmpty()) {
            return;
        }
        Result<PhotoSummary> added = useCases.addPhoto().execute(albumId, file.get());
        if (!added.isSuccess()) {
            showError(added.getMessage());
            return;
        }
        reloadAndShow(added.getValue().id());
    }

    private void openTextsDialog() {
        PhotoSummary photo = photos.get(current);
        new PhotoTextsDialog(this, photo,
                (title, description) -> useCases.editPhotoTexts().execute(albumId, photo.id(), title, description))
                .showDialog()
                .ifPresent(saved -> reloadAndShow(saved.id()));
    }

    private void removeCurrentPhoto() {
        PhotoSummary photo = photos.get(current);
        Result<PhotoRemoval> result = useCases.removePhoto().execute(albumId, photo.id());
        if (!result.isSuccess()) {
            showError(result.getMessage());
            return;
        }
        reloadAndShow(null);
        showInfo(result.getValue().movedToTrash()
                ? "Das Foto liegt jetzt im Papierkorb."
                : "Das Foto ist aus diesem Album entfernt und bleibt in seinen anderen Alben.");
    }

    private void editTags() {
        PhotoSummary photo = photos.get(current);
        String input = JOptionPane.showInputDialog(this,
                "Tags durch Komma getrennt, höchstens 5 mit je 1 bis 20 Zeichen:", String.join(", ", photo.tags()));
        if (input == null) {
            return;
        }
        List<String> tags = input.isBlank() ? List.of() : Arrays.asList(input.split(",", -1));
        Result<PhotoSummary> saved = useCases.editPhotoTags().execute(albumId, photo.id(), tags);
        if (!saved.isSuccess()) {
            showError(saved.getMessage());
            return;
        }
        reloadAndShow(saved.getValue().id());
    }

    private void applyFilter(String tag) {
        filter = tag;
        reloadAndShow(null);
    }

    /**
     * Lädt das Album mit dem aktuellen Filter neu und zeigt das gewünschte Foto, sonst eines in der Nähe der
     * bisherigen Position.
     */
    private void reloadAndShow(UUID photoId) {
        Result<AlbumDetails> reloaded = useCases.openAlbum().execute(albumId, filter);
        if (!reloaded.isSuccess()) {
            showError(reloaded.getMessage());
            return;
        }
        List<UUID> ids = reloaded.getValue().photos().stream().map(PhotoSummary::id).toList();
        int index = photoId != null && ids.contains(photoId) ? ids.indexOf(photoId) : Math.min(current, ids.size() - 1);
        showAlbum(reloaded.getValue(), Math.max(0, index));
    }

    private void showError(String text) {
        message.setForeground(ERROR_COLOR);
        message.setText(text);
    }

    private void showInfo(String text) {
        message.setForeground(UIManager.getColor("Label.foreground"));
        message.setText(text);
    }

    private Result<BufferedImage> loadImage(UUID photoId) {
        Result<byte[]> data = useCases.loadPhoto().execute(photoId);
        if (!data.isSuccess()) {
            return Result.failure(data.getMessage());
        }
        return ImageDecoder.decode(data.getValue(), IMAGE_WIDTH, IMAGE_HEIGHT);
    }

    private static String hitCount(int count) {
        return count == 1 ? "1 Treffer" : count + " Treffer";
    }

    private static String photoCount(int count) {
        return count == 1 ? "1 Foto" : count + " Fotos";
    }
}
