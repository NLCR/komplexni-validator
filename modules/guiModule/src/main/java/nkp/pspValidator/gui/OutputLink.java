package nkp.pspValidator.gui;

import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;

import java.io.File;
import java.util.function.Supplier;

/**
 * Odkaz na výstup dokončené validace (protokol XML, textový log) s ikonou „Zobrazit ve složce“. Je vidět i tehdy, když
 * výstup nevznikl: pak je celý šedý a neaktivní a bublina řekne, kde se vytváření zapíná. Uživatel tak vidí, jaké
 * výstupy existují.
 */
final class OutputLink {

    /** Třída položky, jejíž výstup nevznikl (šedý text a šedá ikona složky). */
    static final String MISSING_CLASS = "output-missing";

    private final HBox item;
    private final Hyperlink link;
    private final Tooltip missingTooltip;

    /**
     * Odkaz a ikonu složky zabalí do společné položky na jeho místě v řadě (bublina nad neaktivním odkazem funguje jen
     * na obalu, neaktivní prvek ji nezobrazí).
     */
    OutputLink(Hyperlink link, Supplier<File> file, Output output) {
        this.link = link;
        this.missingTooltip = new Tooltip(output.missingText());
        Parent parent = link.getParent();
        if (!(parent instanceof Pane)) {
            throw new IllegalStateException("odkaz na výstup musí být v Pane");
        }
        ObservableList<Node> children = ((Pane) parent).getChildren();
        int index = children.indexOf(link);
        item = new HBox();
        item.getStyleClass().add("output-link");
        children.set(index, item);
        item.getChildren().add(link);
        Links.addRevealLinkAfter(link, file);
    }

    /**
     * @param shown     zda se výstupy validace vůbec ukazují (validace doběhla)
     * @param available zda výstup vznikl
     */
    void update(boolean shown, boolean available) {
        item.setVisible(shown);
        item.setManaged(shown);
        boolean missing = shown && !available;
        //ikona složky je na stav odkazu navázaná (Links.addRevealLinkAfter)
        link.setDisable(missing);
        item.getStyleClass().remove(MISSING_CLASS);
        Tooltip.uninstall(item, missingTooltip);
        if (missing) {
            item.getStyleClass().add(MISSING_CLASS);
            Tooltip.install(item, missingTooltip);
        }
    }

    /** Výstup validace, jak se jmenuje v odkazech. */
    enum Output {
        XML_PROTOCOL("Protokol XML"),
        TXT_LOG("Textový log");

        private final String label;

        Output(String label) {
            this.label = label;
        }

        String getLabel() {
            return label;
        }

        /** Bublina nad šedou položkou: proč výstup není a kde se zapíná. */
        String missingText() {
            return label + " se u této validace nevytvořil. Zapnout ho lze v dialogu Nová validace nebo v Nastavení.";
        }
    }
}
