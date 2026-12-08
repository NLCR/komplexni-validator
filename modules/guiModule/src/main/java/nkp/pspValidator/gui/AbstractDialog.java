package nkp.pspValidator.gui;

import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.net.URL;

/**
 * Created by Martin Řehánek on 20.12.16.
 */
public abstract class AbstractDialog {

    final Stage stage;
    final Main main;
    /** kontroler naposledy otevřeného dialogu (pro SnapshotMode) */
    private DialogController controller;

    public AbstractDialog(Stage stage, Main main) {
        this.stage = stage;
        this.main = main;
    }

    /** Společné styly všech oken (barvy, kostra dialogu, tlačítka); vlastní CSS dialogu má přednost. */
    public static final String BASE_CSS = "/css/base.css";
    static final String BASE_MAC_CSS = "/css/base-mac.css";

    public abstract URL getFxmlResource();

    public abstract int getWidth();

    public abstract int getHeight();

    public abstract String getTitle();

    public abstract boolean isResizable();

    public abstract void setControllerData(DialogController controller);

    public void show() {
        prepare();
        if (!stage.isShowing()) {
            stage.showAndWait();
        }
    }

    /**
     * Otevře dialog bez blokování (pro SnapshotMode); vrátí použitý Stage.
     */
    public Stage showNonBlocking() {
        prepare();
        if (!stage.isShowing()) {
            stage.show();
        }
        return stage;
    }

    /** Kontroler dialogu po {@link #show()} nebo {@link #showNonBlocking()}, jinak null. */
    DialogController getController() {
        return controller;
    }

    /**
     * Spustí akci, až bude okno {@code window} úplně zavřené (tlačítkem, Esc i křížkem). Pro akce, které zavírají
     * vlastníka okna (dotaz nad Nastavením zavře Nastavení), místo {@code setOnHidden}.
     * <p>
     * Událost {@code WINDOW_HIDDEN} JavaFX posílá uprostřed skrývání: nativní okno je už skryté, ale scéna a nativní okno
     * se uvolní až po obsluhách. Zavře-li obsluha vlastníka, Windows s ním zruší i vlastněná nativní okna, takže
     * dokončení skrytí (odpojení scény) hodí {@code IllegalStateException: The window has already been closed}
     * a scéna dotazu zůstane registrovaná u neexistujícího okna. Při jejím dalším vykreslení se výjimka opakuje
     * v {@code GlassScene.releaseSynchronization} dřív, než se uvolní zámek vykreslování ({@code ViewPainter.renderLock}),
     * vlákno JavaFX si ho ponechá a vykreslovací vlákno na něm navždy čeká: celé GUI zamrzne. Posluchač vlastnosti
     * {@code showing} se volá až po úplném zavření okna (uvolnění scény i nativního okna), tam už zavření vlastníka
     * nevadí. Na macOS se vlastněná okna se zavřením vlastníka nativně neruší, proto se to tam neprojeví.
     */
    public static void whenClosed(Window window, Runnable action) {
        window.showingProperty().addListener(new ChangeListener<Boolean>() {
            @Override
            public void changed(ObservableValue<? extends Boolean> observable, Boolean oldValue, Boolean newValue) {
                if (!newValue) {
                    observable.removeListener(this);
                    action.run();
                }
            }
        });
    }

    /** Přidá společný base.css do scény (stylesheety uzlů v FXML mají přednost před stylesheety scény). */
    static void addBaseStylesheet(Scene scene) {
        URL css = AbstractDialog.class.getResource(BASE_CSS);
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        //na macOS JavaFX 17 nevykresli tucny rez systemoveho pisma, viz base-mac.css
        if (System.getProperty("os.name", "").toLowerCase().contains("mac")) {
            URL macCss = AbstractDialog.class.getResource(BASE_MAC_CSS);
            if (macCss != null) {
                scene.getStylesheets().add(macCss.toExternalForm());
            }
        }
    }

    /**
     * Levý horní roh okna o velikosti {@code width} x {@code height}: vycentrované nad {@code owner} (okno, z něhož se
     * otevírá) a posunuté tak, aby bylo celé ve viditelné ploše obrazovky {@code screen}; bez vlastníka uprostřed této
     * plochy. Okno větší než plocha začíná v jejím levém horním rohu, aby zůstalo dosažitelné jeho záhlaví.
     *
     * @param owner  obdélník okna vlastníka v souřadnicích obrazovky, nebo null
     * @param screen viditelná plocha obrazovky (bez hlavního panelu, Docku a pruhu nabídek)
     */
    static Point2D positionOver(Rectangle2D owner, Rectangle2D screen, double width, double height) {
        Rectangle2D base = owner != null ? owner : screen;
        double x = base.getMinX() + (base.getWidth() - width) / 2;
        double y = base.getMinY() + (base.getHeight() - height) / 2;
        x = Math.max(screen.getMinX(), Math.min(x, screen.getMaxX() - width));
        y = Math.max(screen.getMinY(), Math.min(y, screen.getMaxY() - height));
        return new Point2D(x, y);
    }

    /** Nejbližší zobrazené okno v řetězu vlastníků okna {@code window}, nebo null. */
    static Window showingOwner(Window window) {
        Window owner = window instanceof Stage ? ((Stage) window).getOwner() : null;
        while (owner != null && !(owner.isShowing() && !Double.isNaN(owner.getX()) && !Double.isNaN(owner.getWidth()))) {
            owner = owner instanceof Stage ? ((Stage) owner).getOwner() : null;
        }
        return owner;
    }

    /** Obdélník okna v souřadnicích obrazovky, nebo null. */
    static Rectangle2D boundsOf(Window window) {
        return window == null ? null : new Rectangle2D(window.getX(), window.getY(), window.getWidth(), window.getHeight());
    }

    /**
     * Viditelná plocha obrazovky, na které leží střed okna {@code owner}; když okno není nebo jeho střed neleží na
     * žádné obrazovce, plocha primární obrazovky.
     */
    static Rectangle2D screenBoundsFor(Window owner) {
        if (owner != null) {
            double centerX = owner.getX() + owner.getWidth() / 2;
            double centerY = owner.getY() + owner.getHeight() / 2;
            for (Screen screen : Screen.getScreens()) {
                if (screen.getBounds().contains(centerX, centerY)) {
                    return screen.getVisualBounds();
                }
            }
        }
        return Screen.getPrimary().getVisualBounds();
    }

    /**
     * Přesune už zobrazené okno nad jeho vlastníka (viz {@link #positionOver}). Pro okna vytvořená mimo
     * {@link AbstractDialog} (dotazy, podrobnosti), jejichž velikost je známá až po zobrazení: volat z {@code onShown}.
     */
    static void centerOverOwner(Stage window) {
        Window owner = showingOwner(window);
        Point2D position = positionOver(boundsOf(owner), screenBoundsFor(owner), window.getWidth(), window.getHeight());
        window.setX(position.getX());
        window.setY(position.getY());
    }

    private void prepare() {
        try {
            // FIXME: 10.4.18 nefunguje, u vetsiny dialogu vraci isResizable() false, presto se daji zvetsovat
            stage.setResizable(isResizable());
            stage.setTitle(getTitle());
            //set size; height is limited by the visible screen area so that bottom buttons stay reachable
            //(kv.maxDialogHeight is a dev hook to simulate a small screen, see SnapshotMode)
            //obrazovka, na ktere je okno, z nehoz se dialog otevira (pri vice monitorech nemusi byt primarni)
            Window owner = showingOwner(stage);
            Rectangle2D visualBounds = screenBoundsFor(owner);
            double maxHeight = visualBounds.getHeight();
            Integer devMaxHeight = Integer.getInteger("kv.maxDialogHeight");
            if (devMaxHeight != null) {
                maxHeight = Math.min(maxHeight, devMaxHeight);
            }
            double height = Math.min(getHeight(), maxHeight);
            stage.setWidth(getWidth());
            stage.setMinWidth(getWidth());
            stage.setHeight(height);
            stage.setMinHeight(Math.min(height, 400));
            //nad oknem, z nehoz se dialog otevira; bez nej uprostred viditelne plochy obrazovky
            Point2D position = positionOver(boundsOf(owner), visualBounds, getWidth(), height);
            stage.setX(position.getX());
            stage.setY(position.getY());

            FXMLLoader loader = new FXMLLoader(getFxmlResource());
            Parent root = (Parent) loader.load();
            Links.markExternalLinks(root);
            Scene scene = new Scene(root);
            addBaseStylesheet(scene);
            stage.setScene(scene);
            DialogController controller = loader.getController();
            this.controller = controller;
            stage.setOnCloseRequest(controller.getOnCloseEventHandler());
            controller.setMain(main);
            controller.setStage(stage);
            setControllerData(controller);
            controller.startNow();
        } catch (Exception e) {
            //should never happen
            throw new RuntimeException(e);
        }
    }
}
