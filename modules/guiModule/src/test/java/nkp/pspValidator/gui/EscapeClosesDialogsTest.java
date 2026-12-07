package nkp.pspValidator.gui;

import javafx.event.ActionEvent;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Esc v oknech GUI. Esc spouští tlačítko s {@code cancelButton="true"}, takže se hlídá, které tlačítko a jakou akci
 * každé okno má. Test běží bez displeje nad FXML (okno samotné bez JavaFX toolkitu otevřít nejde).
 * <p>
 * Očekávání vychází ze zadání, ne z kódu:
 * <ul>
 * <li>informační okna (O aplikaci, obsah slovníku, vývojářské okno) a Nová validace: Esc zavře;</li>
 * <li>Nastavení: Esc je totéž co Zavřít/Zrušit, tedy {@code cancel}, který se při neuložených změnách zeptá
 * (nikdy přímé zavření okna);</li>
 * <li>okna s běžící operací (aktualizace slovníku, rozbalení ZIP): Esc jde přes {@code closeOrCancel} resp.
 * {@code cancelOrClose}, které operaci respektují, nikdy přes přímé zavření;</li>
 * <li>kontrola nástrojů: Esc je totéž co Pokračovat (to je za běhu kontroly zakázané, takže tehdy nedělá nic);</li>
 * <li>inicializace validačních dat: Esc nedělá nic (křížek v chybovém stavu ukončuje aplikaci, Esc nesmí).</li>
 * </ul>
 */
public class EscapeClosesDialogsTest {

    private static final String NONE = "";

    private static class Dialog {
        final String fxml;
        final String escapeAction;
        final String controller;

        Dialog(String fxml, String escapeAction, String controller) {
            this.fxml = fxml;
            this.escapeAction = escapeAction;
            this.controller = controller;
        }
    }

    private static final Dialog[] DIALOGS = {
            new Dialog("aboutAppDialog.fxml", "closeDialog", "nkp.pspValidator.gui.AboutAppDialogController"),
            new Dialog("dictionaryContentDialog.fxml", "closeDialog", "nkp.pspValidator.gui.DictionaryContentDialogController"),
            new Dialog("devDialog.fxml", "closeDialog", "nkp.pspValidator.gui.dev.DevDialogController"),
            new Dialog("newValidationDialog.fxml", "closeDialog", "nkp.pspValidator.gui.NewValidationDialogController"),
            new Dialog("settingsDialog.fxml", "cancel", "nkp.pspValidator.gui.SettingsDialogController"),
            new Dialog("dictionaryUpdateDialog.fxml", "closeOrCancel", "nkp.pspValidator.gui.DictionaryUpdateDialogController"),
            new Dialog("unzipAndValidateDialog.fxml", "cancelOrClose", "nkp.pspValidator.gui.UnzipAndValidateDialogController"),
            new Dialog("externalUtilsCheckDialog.fxml", "continueInApp", "nkp.pspValidator.gui.ExternalUtilsCheckDialogController"),
            new Dialog("validationDataInitialization.fxml", NONE, "nkp.pspValidator.gui.ValidationDataInitializationDialogController"),
    };

    private static List<Element> cancelButtons(String fxml) throws Exception {
        try (InputStream in = EscapeClosesDialogsTest.class.getResourceAsStream("/fxml/" + fxml)) {
            assertNotNull("chybí /fxml/" + fxml, in);
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            NodeList buttons = doc.getElementsByTagName("Button");
            List<Element> result = new ArrayList<>();
            for (int i = 0; i < buttons.getLength(); i++) {
                Element button = (Element) buttons.item(i);
                if ("true".equals(button.getAttribute("cancelButton"))) {
                    result.add(button);
                }
            }
            return result;
        }
    }

    @Test
    public void escapeActionOfEachDialog() throws Exception {
        for (Dialog dialog : DIALOGS) {
            List<Element> cancel = cancelButtons(dialog.fxml);
            if (dialog.escapeAction.isEmpty()) {
                assertTrue(dialog.fxml + ": Esc nemá nic dělat, ale je tam cancelButton", cancel.isEmpty());
            } else {
                assertEquals(dialog.fxml + ": právě jedno tlačítko cancelButton", 1, cancel.size());
                assertEquals(dialog.fxml, "#" + dialog.escapeAction, cancel.get(0).getAttribute("onAction"));
            }
        }
    }

    /** Akce Esc musí v řadiči opravdu existovat (překlep v FXML by se projevil až po stisku). */
    @Test
    public void escapeActionExistsInController() throws Exception {
        for (Dialog dialog : DIALOGS) {
            if (dialog.escapeAction.isEmpty()) {
                continue;
            }
            Class<?> controller = Class.forName(dialog.controller);
            boolean found = false;
            for (Method method : controller.getMethods()) {
                if (method.getName().equals(dialog.escapeAction)
                        && method.getParameterCount() == 1 && method.getParameterTypes()[0] == ActionEvent.class) {
                    found = true;
                }
            }
            if (!found) {
                fail(dialog.controller + " nemá public metodu " + dialog.escapeAction + "(ActionEvent)");
            }
        }
    }

    /** Všechna dialogová FXML jsou v tabulce, aby nové okno nezůstalo bez rozhodnutí o Esc. */
    @Test
    public void everyDialogFxmlIsCovered() {
        String[] files = new File("src/main/resources/fxml").list((d, name) -> name.endsWith(".fxml"));
        assertNotNull(files);
        for (String file : files) {
            if (file.equals("main.fxml")) {
                continue; //hlavní okno není dialog
            }
            boolean covered = false;
            for (Dialog dialog : DIALOGS) {
                covered |= dialog.fxml.equals(file);
            }
            assertTrue(file + " chybí v tabulce oken s Esc", covered);
        }
    }
}
