package nkp.pspValidator.cli;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/**
 * Issue #186: když CLI nedokáže určit typ dokumentu a verzi DMF (chybí nebo je zdvojený soubor PRIMARY-METS či INFO,
 * soubor není well-formed, neznámý METS/@TYPE, verze bez fDMF, prázdný adresář), vznikne přesto protokol: platný
 * podle dnešního validationProtocol.xsd, fdmf type="Neurčeno" a prázdná verze, jedna sekce, jedno pravidlo, jediná
 * chyba (ERROR) s důvodem z hlášky detektoru, verdikt INVALID, bez package/info. Návratový kód zůstává 1, hláška na
 * chybovém výstupu zůstává. Skupina balíků po takovém balíku pokračuje dalším.
 * <p>
 * Očekávané texty důvodů jsou převzaté z dosavadních hlášek detektoru DMF (DmfDetector) a CLI (chybějící fDMF),
 * zadání je výslovně nemění.
 */
public class UnrecognizedPackageProtocolTest {

    private static final String RES = "../sharedModule/src/test/resources/";
    private static final String CONFIG = "../sharedModule/src/main/resources/nkp/pspValidator/shared/validatorConfig";
    private static final File PROTOCOL_XSD = new File(CONFIG, "xsd/validationProtocol.xsd");
    private static final String CLIPPING_02 = RES + "fund_unit_0.2/valid_clipping/nk-00027x";
    private static final String NS = "http://www.nkp.cz/pspValidator/3.0/validationProtocol";

    private static final String METS_EPE = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
            + "<mets:mets xmlns:mets=\"http://www.loc.gov/METS/\" LABEL=\"x\" TYPE=\"electronic_periodical\"/>";
    private static final String NO_METS = "v kořenovém adresáři balíku nebyl nalezen soubor PRIMARY-METS, typ dokumentu proto nelze určit";

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private PrintStream origOut;
    private PrintStream origErr;
    private ByteArrayOutputStream out;
    private ByteArrayOutputStream err;

    @Before
    public void redirect() throws Exception {
        origOut = System.out;
        origErr = System.err;
        out = new ByteArrayOutputStream();
        err = new ByteArrayOutputStream();
        System.setOut(new PrintStream(out, true, "UTF-8"));
        System.setErr(new PrintStream(err, true, "UTF-8"));
    }

    @After
    public void restore() {
        System.setOut(origOut);
        System.setErr(origErr);
    }

    // ---------------------------------------------------------------- jeden balík

    @Test
    public void noMets() throws Exception {
        File psp = pkg("bez-mets", "info_x.xml", info("2.6"));
        assertUnrecognized(psp, NO_METS);
    }

    @Test
    public void emptyDirectory() throws Exception {
        // adresář, který vůbec není balík
        assertUnrecognized(tmp.newFolder("prazdny"), NO_METS);
    }

    @Test
    public void twoMets() throws Exception {
        File psp = pkg("dva-mets", "mets_a.xml", METS_EPE, "mets_b.xml", METS_EPE, "info_x.xml", info("2.6"));
        String reason = runUnrecognized(psp);
        // pořadí souborů v hlášce závisí na souborovém systému
        assertTrue(reason, reason.equals("nalezeno více možných souborů PRIMARY-METS (mets_a.xml, mets_b.xml), není jasné, který použít pro zjištění typu dokumentu")
                || reason.equals("nalezeno více možných souborů PRIMARY-METS (mets_b.xml, mets_a.xml), není jasné, který použít pro zjištění typu dokumentu"));
    }

    @Test
    public void noInfo() throws Exception {
        File psp = pkg("bez-info", "mets_x.xml", METS_EPE);
        assertUnrecognized(psp, "nenalezen soubor INFO pro zjištění verze standardu DMF");
    }

    @Test
    public void twoInfos() throws Exception {
        File psp = pkg("dva-info", "mets_x.xml", METS_EPE, "info_a.xml", info("2.6"), "info_b.xml", info("2.5"));
        assertUnrecognized(psp, "nalezeno více možných souborů INFO, není jasné, který použít pro zjištění verze standardu DMF");
    }

    @Test
    public void brokenMetsXml() throws Exception {
        File psp = pkg("rozbity-mets", "mets_x.xml", "<mets:mets xmlns:mets=\"x\"", "info_x.xml", info("2.6"));
        String reason = runUnrecognized(psp);
        String prefix = "chyba parsování xml v souboru " + new File(psp, "mets_x.xml").getAbsolutePath() + ": ";
        assertTrue(reason, reason.startsWith(prefix) && reason.length() > prefix.length());
    }

    @Test
    public void brokenInfoXml() throws Exception {
        File psp = pkg("rozbity-info", "mets_x.xml", METS_EPE, "info_x.xml", "<info><metadataversion>2.6");
        String reason = runUnrecognized(psp);
        String prefix = "chyba parsování xml v souboru " + new File(psp, "info_x.xml").getAbsolutePath() + ": ";
        assertTrue(reason, reason.startsWith(prefix) && reason.length() > prefix.length());
    }

    @Test
    public void unknownMetsType() throws Exception {
        File psp = pkg("neznamy-typ", "mets_x.xml", METS_EPE.replace("electronic_periodical", "Kniha"), "info_x.xml", info("2.6"));
        assertUnrecognized(psp, "atribut TYPE elementu mets neobsahuje korektní typ (Monograph/Periodical/sound recording/"
                + "audio cylinder/audio disc/digital audio/data_disc/Clipping/Clipping index/Card index/electronic_monograph/"
                + "electronic_periodical/electronic_coll_journal), ale hodnotu 'Kniha'");
    }

    @Test
    public void versionWithoutFdmf() throws Exception {
        File psp = pkg("verze-bez-fdmf", "mets_x.xml", METS_EPE, "info_x.xml", info("1.7.1"));
        File xml = new File(tmp.getRoot(), "protokol.xml");
        assertEquals(1, Main.run(null, validate(psp, xml)));
        String reason = "Pro zjištěnou verzi standardu E-periodika 1.7.1 není definována fDMF (formalizovaná DMF). "
                + "Podporované verze (E-periodika): 2.3, 2.4, 2.5, 2.6. "
                + "Pokud balík odpovídá jiné verzi, lze ji vynutit volbou --forced-dmf-epe-version VERZE "
                + "(verzi v balíku zjišťuje validátor z info.xml, element metadataversion).";
        assertProtocol(xml, psp, reason);
        // na chybovém výstupu hláška jako dřív, jen bez „protokol nevznikl“ (protokol teď vzniká)
        assertTrue(stderr(), stderr().startsWith("Chyba: balík nebyl zvalidován. Pro zjištěnou verzi standardu E-periodika 1.7.1"));
        assertFalse(stderr(), stderr().contains("protokol nevznikl"));
        assertTrue(stdout(), stdout().contains("\tERROR: " + reason));
        assertTrue(stdout(), stdout().contains("balík je: nevalidní"));
    }

    @Test
    public void versionDetectedFromInfoWithFdmfIsNotAffected() throws Exception {
        // protipříklad k versionWithoutFdmf: stejný minimální balík s existující verzí se normálně zvaliduje
        File psp = pkg("verze-s-fdmf", "mets_x.xml", METS_EPE, "info_x.xml", info("2.6"));
        File xml = new File(tmp.getRoot(), "protokol.xml");
        assertEquals(0, Main.run(null, validate(psp, xml)));
        Document doc = parseValid(xml);
        Element fdmf = single(doc, "fdmf");
        assertEquals("E-periodika", fdmf.getAttribute("type"));
        assertEquals("2.6", fdmf.getAttribute("version"));
        assertFalse(stdout(), stdout().contains("Rozpoznání balíku"));
    }

    @Test
    public void withoutRequestedProtocolNoFileIsCreated() throws Exception {
        File psp = pkg("bez-protokolu", "mets_x.xml", METS_EPE);
        List<String> before = listAll(tmp.getRoot());
        assertEquals(1, Main.run(null, concat(base("VALIDATE_PSP"), "--" + Params.PSP, psp.getPath())));
        assertEquals(before, listAll(tmp.getRoot()));
        // textový protokol na standardní výstup vznikne i tak
        assertTrue(stdout(), stdout().contains("\tERROR: nenalezen soubor INFO pro zjištění verze standardu DMF"));
        assertTrue(stdout(), stdout().contains("balík je: nevalidní"));
        assertEquals("Chyba: nenalezen soubor INFO pro zjištění verze standardu DMF", stderr().trim());
    }

    @Test
    public void protocolDirGetsProtocolNamedAfterPackage() throws Exception {
        File psp = pkg("do-adresare", "info_x.xml", info("2.6"));
        File protocols = tmp.newFolder("protokoly");
        assertEquals(1, Main.run(null, concat(base("VALIDATE_PSP"), "--" + Params.PSP, psp.getPath(),
                "--" + Params.XML_PROTOCOL_DIR, protocols.getPath())));
        String[] files = protocols.list();
        assertEquals(1, files.length);
        assertTrue(files[0], files[0].endsWith("_do-adresare.xml"));
        assertProtocol(new File(protocols, files[0]), psp, NO_METS);
    }

    @Test
    public void verbosityZeroStillWritesProtocol() throws Exception {
        File psp = pkg("v0", "mets_x.xml", METS_EPE);
        File xml = new File(tmp.getRoot(), "protokol.xml");
        assertEquals(1, Main.run(null, concat(validate(psp, xml), "-v", "0")));
        assertProtocol(xml, psp, "nenalezen soubor INFO pro zjištění verze standardu DMF");
        assertFalse(stdout(), stdout().contains("\tERROR:"));
        assertTrue(stdout(), stdout().contains("balík je: nevalidní"));
    }

    // ---------------------------------------------------------------- skupina

    @Test
    public void groupContinuesAfterUnrecognizedPackage() throws Exception {
        File group = tmp.newFolder("skupina");
        // validní balík, dva nerozpoznané balíky (dva METS, chybí INFO) a zvalidovaný nevalidní balík (minimální
        // e-periodikum 2.6); pořadí zpracování závisí na souborovém systému, se dvěma nerozpoznanými balíky je ale
        // aspoň jeden z nich zpracován před jiným balíkem, takže test pozná, kdyby běh po prvním skončil
        copyDir(new File(CLIPPING_02).toPath(), new File(group, "nk-00027x").toPath());
        File broken = new File(group, "dva-mets");
        assertTrue(broken.mkdir());
        write(broken, "mets_a.xml", METS_EPE);
        write(broken, "mets_b.xml", METS_EPE);
        write(broken, "info_x.xml", info("2.6"));
        File noInfo = new File(group, "bez-info");
        assertTrue(noInfo.mkdir());
        write(noInfo, "mets_x.xml", METS_EPE);
        File epe = new File(group, "epe");
        assertTrue(epe.mkdir());
        write(epe, "mets_x.xml", METS_EPE);
        write(epe, "info_x.xml", info("2.6"));
        File protocols = tmp.newFolder("protokoly");

        assertEquals(1, Main.run(null, concat(base("VALIDATE_PSP_GROUP"), "--" + Params.PSP_GROUP, group.getPath(),
                "--" + Params.XML_PROTOCOL_DIR, protocols.getPath())));

        // zpracovaly se všechny čtyři balíky (dřív první nerozpoznaný balík ukončil celý běh)
        assertEquals(4, count(stdout(), "Zpracovávám PSP balík "));
        String[] files = protocols.list();
        Arrays.sort(files);
        assertEquals(Arrays.toString(files), 4, files.length);
        List<String> found = new ArrayList<>();
        for (String name : files) {
            Document doc = parseValid(new File(protocols, name));
            String pkg = name.substring(name.lastIndexOf('_') + 1, name.length() - ".xml".length());
            found.add(pkg + " " + single(doc, "fdmf").getAttribute("type") + " "
                    + single(doc, "fdmf").getAttribute("version") + " " + topSummary(doc).getAttribute("verdict"));
        }
        found.sort(null);
        assertEquals(Arrays.asList("bez-info Neurčeno  INVALID", "dva-mets Neurčeno  INVALID", "epe E-periodika 2.6 INVALID", "nk-00027x Jednotky fondu 0.2 VALID"), found);
        assertEquals(2, count(stderr(), "Chyba:"));
        assertEquals(1, count(stderr(), "Chyba: nalezeno více možných souborů PRIMARY-METS"));
        assertEquals(1, count(stderr(), "Chyba: nenalezen soubor INFO pro zjištění verze standardu DMF"));
        assertEquals(1, count(stdout(), "balík je: validní"));
        assertEquals(3, count(stdout(), "balík je: nevalidní"));
    }

    // ---------------------------------------------------------------- pomocné

    /** Spustí validaci s XML protokolem, ověří kód 1, protokol a výstupy a vrátí text jediné chyby. */
    private String runUnrecognized(File psp) throws Exception {
        File xml = new File(tmp.getRoot(), "protokol.xml");
        assertEquals(1, Main.run(null, validate(psp, xml)));
        String reason = problemText(parseValid(xml));
        assertProtocol(xml, psp, reason);
        // u poškozeného XML předchází hlášce řádek „[Fatal Error] …“ parseru (beze změny proti dřívějšku)
        assertTrue(stderr(), stderr().trim().endsWith("Chyba: " + reason));
        assertEquals(stderr(), 1, count(stderr(), "Chyba:"));
        assertTrue(stdout(), stdout().contains("\tERROR: " + reason));
        assertTrue(stdout(), stdout().contains("balík je: nevalidní"));
        return reason;
    }

    private void assertUnrecognized(File psp, String expectedReason) throws Exception {
        assertEquals(expectedReason, runUnrecognized(psp));
    }

    /** Celý protokol nerozpoznaného balíku: platný podle XSD, Neurčeno, jedna sekce, jedno pravidlo, jedna chyba. */
    private void assertProtocol(File xml, File psp, String expectedReason) throws Exception {
        assertTrue(xml.getPath(), xml.isFile());
        Document doc = parseValid(xml);
        Element root = doc.getDocumentElement();
        assertEquals(NS, root.getNamespaceURI());
        assertEquals("package", root.getAttribute("type"));

        Element fdmf = single(doc, "fdmf");
        assertEquals("Neurčeno", fdmf.getAttribute("type"));
        assertTrue(fdmf.hasAttribute("version"));
        assertEquals("", fdmf.getAttribute("version"));

        Element file = single(doc, "file");
        assertEquals(psp.getName(), file.getAttribute("fileName"));
        assertEquals(psp.getAbsoluteFile().getParentFile().getAbsolutePath(), file.getAttribute("parentDir"));
        assertEquals(0, doc.getElementsByTagNameNS(NS, "info").getLength());

        Element summary = topSummary(doc);
        assertEquals("INVALID", summary.getAttribute("verdict"));
        Element globalProblems = (Element) summary.getElementsByTagNameNS(NS, "problems").item(0);
        assertEquals("1", globalProblems.getAttribute("total"));
        assertEquals("1", globalProblems.getAttribute("ERROR"));
        assertEquals("", globalProblems.getAttribute("WARNING"));
        assertEquals("", globalProblems.getAttribute("INFO"));

        Element section = single(doc, "section");
        assertEquals("Rozpoznání balíku", section.getAttribute("name"));
        Element rule = single(doc, "rule");
        assertEquals("PACKAGE_RECOGNIZED", rule.getAttribute("name"));
        assertFalse(rule.getAttribute("description").isEmpty());

        Element problem = single(doc, "problem");
        assertEquals("ERROR", problem.getAttribute("level"));
        assertEquals(expectedReason, problem.getTextContent());
    }

    /** Souhrn celého protokolu (první summary, přímý potomek kořene). */
    private static Element topSummary(Document doc) {
        Element summary = (Element) doc.getDocumentElement().getElementsByTagNameNS(NS, "summary").item(0);
        assertEquals(doc.getDocumentElement(), summary.getParentNode());
        return summary;
    }

    private static String problemText(Document doc) {
        return single(doc, "problem").getTextContent();
    }

    private static Element single(Document doc, String localName) {
        NodeList nodes = doc.getElementsByTagNameNS(NS, localName);
        assertEquals(localName, 1, nodes.getLength());
        return (Element) nodes.item(0);
    }

    private static Document parseValid(File xml) throws Exception {
        SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema(PROTOCOL_XSD).newValidator()
                .validate(new StreamSource(xml));
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(xml);
    }

    private File pkg(String name, String... filesAndContents) throws Exception {
        File dir = tmp.newFolder(name);
        for (int i = 0; i < filesAndContents.length; i += 2) {
            write(dir, filesAndContents[i], filesAndContents[i + 1]);
        }
        return dir;
    }

    private static void write(File dir, String name, String content) throws Exception {
        Files.write(new File(dir, name).toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    private static String info(String version) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<info><metadataversion>" + version + "</metadataversion></info>";
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
            n++;
        }
        return n;
    }

    private static List<String> listAll(File root) throws Exception {
        List<String> result = new ArrayList<>();
        try (java.util.stream.Stream<Path> paths = Files.walk(root.toPath())) {
            paths.forEach(p -> result.add(root.toPath().relativize(p).toString()));
        }
        result.sort(null);
        return result;
    }

    private String stdout() throws Exception {
        return out.toString("UTF-8");
    }

    private String stderr() throws Exception {
        return err.toString("UTF-8");
    }

    private static String[] base(String action) {
        return concat(new String[]{"--disable-imagemagick", "--disable-jhove", "--disable-jpylyzer", "--disable-kakadu",
                "--disable-mp3val", "--disable-shntool", "--disable-checkmate", "--disable-verapdf", "--disable-epubcheck",
                "--" + Params.ACTION, action, "--" + Params.CONFIG_DIR, CONFIG});
    }

    private static String[] validate(File psp, File xmlProtocol) {
        return concat(base("VALIDATE_PSP"), "--" + Params.PSP, psp.getPath(), "--" + Params.XML_PROTOCOL_FILE, xmlProtocol.getPath());
    }

    private static String[] concat(String[] a, String... b) {
        String[] r = new String[a.length + b.length];
        System.arraycopy(a, 0, r, 0, a.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    private static void copyDir(Path src, Path dst) throws Exception {
        Files.walkFileTree(src, new SimpleFileVisitor<Path>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws java.io.IOException {
                Files.createDirectories(dst.resolve(src.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws java.io.IOException {
                Files.copy(file, dst.resolve(src.relativize(file).toString()));
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
