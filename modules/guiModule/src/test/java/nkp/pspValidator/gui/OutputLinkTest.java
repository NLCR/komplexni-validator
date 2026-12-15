package nkp.pspValidator.gui;

import org.junit.BeforeClass;
import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Odkazy na výstupy validace v horní liště a u vybraného balíku skupiny: protokol XML, textový log a ozubené kolo do
 * Nastavení (varianta H, rozhodnutí uživatele 15. 12. 2026). Běží bez displeje nad FXML; vzhled šedých položek ověřují
 * snímky ({@code runSnapshots}).
 */
public class OutputLinkTest {

    private static Document fxml;

    @BeforeClass
    public static void load() throws Exception {
        try (InputStream in = OutputLinkTest.class.getResourceAsStream("/fxml/main.fxml")) {
            assertNotNull(in);
            fxml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
        }
    }

    private static Element byId(String id) {
        NodeList links = fxml.getElementsByTagName("Hyperlink");
        for (int i = 0; i < links.getLength(); i++) {
            Element link = (Element) links.item(i);
            if (id.equals(link.getAttribute("fx:id"))) {
                return link;
            }
        }
        throw new AssertionError("v main.fxml chybí odkaz " + id);
    }

    /** Odkazy ve stejné řadě jako daný odkaz, v pořadí zleva. */
    private static List<String> linksInRow(String id) {
        List<String> ids = new ArrayList<>();
        NodeList siblings = byId(id).getParentNode().getChildNodes();
        for (int i = 0; i < siblings.getLength(); i++) {
            Node node = siblings.item(i);
            if (node instanceof Element && "Hyperlink".equals(node.getNodeName())) {
                ids.add(((Element) node).getAttribute("fx:id"));
            }
        }
        return ids;
    }

    @Test
    public void settingsWheelFollowsOutputsInHeader() {
        assertEquals(Arrays.asList("xmlLogLink", "txtLogLink", "outputSettingsLink"), linksInRow("xmlLogLink"));
        assertEquals("#showOutputSettings", byId("outputSettingsLink").getAttribute("onAction"));
    }

    @Test
    public void settingsWheelFollowsOutputsOfGroupPackage() {
        assertEquals(Arrays.asList("packageXmlLink", "packageTxtLink", "packageOutputSettingsLink"), linksInRow("packageXmlLink"));
        assertEquals("#showOutputSettings", byId("packageOutputSettingsLink").getAttribute("onAction"));
    }

    /** Bublina šedé položky řekne, který výstup chybí a kde se zapíná. */
    @Test
    public void missingOutputIsExplained() {
        assertEquals("Protokol XML se u této validace nevytvořil. Zapnout ho lze v dialogu Nová validace nebo v Nastavení.",
                OutputLink.Output.XML_PROTOCOL.missingText());
        assertEquals("Textový log se u této validace nevytvořil. Zapnout ho lze v dialogu Nová validace nebo v Nastavení.",
                OutputLink.Output.TXT_LOG.missingText());
    }

    /** Popisek odkazu ve FXML je stejný jako název výstupu v bublině. */
    @Test
    public void labelsMatchLinks() {
        assertEquals(OutputLink.Output.XML_PROTOCOL.getLabel(), byId("xmlLogLink").getAttribute("text"));
        assertEquals(OutputLink.Output.TXT_LOG.getLabel(), byId("txtLogLink").getAttribute("text"));
        assertEquals(OutputLink.Output.XML_PROTOCOL.getLabel(), byId("packageXmlLink").getAttribute("text"));
        assertEquals(OutputLink.Output.TXT_LOG.getLabel(), byId("packageTxtLink").getAttribute("text"));
    }
}
