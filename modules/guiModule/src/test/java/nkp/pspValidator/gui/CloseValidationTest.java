package nkp.pspValidator.gui;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import nkp.pspValidator.gui.newvalidation.OutputSettings;
import nkp.pspValidator.gui.newvalidation.ValidationRequest;
import nkp.pspValidator.gui.newvalidation.ValidationSource;
import nkp.pspValidator.gui.newvalidation.VersionSettings;
import nkp.pspValidator.shared.DmfDetector;
import nkp.pspValidator.shared.engine.Level;
import nkp.pspValidator.shared.engine.RulesSection;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

/**
 * „Zavřít validaci“ v hlavním okně: po dokončené, zrušené i neúspěšné validaci balíku a po skupině je okno ve stejném
 * stavu jako čerstvě otevřené (porovnává se s nově načteným main.fxml po stejné inicializaci jako v Main), během běhu
 * zavřít nejde a po zavření jde spustit další validace. Validace balíku se simulují událostmi jádra jako v SnapshotMode
 * (bez validátoru); chyba balíku a skupiny vznikají skutečným během bez Main (validátor nejde sestavit, balík skončí
 * chybou). Potřebuje JavaFX; když toolkit nejde spustit (bez displeje), testy se přeskočí.
 */
public class CloseValidationTest {

    private static boolean fxAvailable;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private MainController window;
    /** stav čerstvě otevřeného okna (vzor pro stav po zavření) */
    private Map<String, Object> fresh;

    @BeforeClass
    public static void startFx() throws Exception {
        try {
            CountDownLatch started = new CountDownLatch(1);
            Platform.startup(started::countDown);
            fxAvailable = started.await(10, TimeUnit.SECONDS);
        } catch (IllegalStateException alreadyRunning) {
            fxAvailable = true;
        } catch (Throwable noToolkit) {
            fxAvailable = false;
        }
        if (fxAvailable) {
            Platform.setImplicitExit(false);
        }
    }

    @Before
    public void setUp() throws Exception {
        Assume.assumeTrue("JavaFX toolkit nejde spustit", fxAvailable);
        window = openWindow();
        fresh = fx(() -> state(window));
    }

    /** Hlavní okno jako v Main.showMainWindow: načtení main.fxml a obnovení prázdného stavu (zde bez Main). */
    private static MainController openWindow() throws Exception {
        return fx(() -> {
            FXMLLoader loader = new FXMLLoader(MainController.class.getResource("/fxml/main.fxml"));
            loader.load();
            MainController controller = loader.getController();
            controller.refreshEmptyStateInfo();
            return controller;
        });
    }

    // ===== testy =====

    /** Vzor sám: čerstvé okno je na úvodní obrazovce a zavřít v něm nic nejde. */
    @Test
    public void freshWindowHasNothingToClose() throws Exception {
        assertEquals(Boolean.TRUE, fresh.get("center.empty"));
        assertEquals(Boolean.FALSE, fresh.get("center.results"));
        assertEquals(Boolean.FALSE, fresh.get("header.visible"));
        assertEquals(MainController.READY_STATUS, fresh.get("status.text"));
        assertEquals(Boolean.TRUE, fresh.get("menu.close.disable"));
        assertEquals(Boolean.FALSE, fresh.get("canClose"));
        //zavreni v prazdnem okne nic nezmeni
        fxRun(() -> window.closeValidation(null));
        assertLikeFresh();
    }

    @Test
    public void closeAfterFinishedPackage() throws Exception {
        File psp = tmp.newFolder("balik-hotovo");
        fxRun(() -> window.beginSyntheticRun(psp));
        window.onInitialization(sections(), rules());
        window.onValidationsFinish(0, new HashMap<Level, Integer>(), true, 10);
        window.completeSyntheticRun();
        waitUntil("validace dokončena", () -> !window.isValidationRunning());

        Map<String, Object> shown = fx(() -> state(window));
        assertEquals(Boolean.TRUE, shown.get("center.results"));
        assertEquals(Boolean.TRUE, shown.get("header.visible"));
        assertEquals(Boolean.TRUE, shown.get("status.dot.visible"));
        assertEquals(Boolean.FALSE, shown.get("menu.close.disable"));
        assertEquals(Boolean.TRUE, shown.get("canClose"));
        //vyber sekce a filtr, ktere zavreni musi zrusit
        fxRun(() -> window.sectionList.getSelectionModel().select(1));
        assertEquals(Collections.singletonList("B"), fx(() -> selectedSections(window)));
        fxRun(() -> window.setFilterChecks(true, false, false, false));

        fxRun(() -> window.closeValidation(null));
        assertLikeFresh();
    }

    /** Zrušeno před ohlášením pravidel: místo výsledků hláška (messageState). */
    @Test
    public void closeAfterCanceledBeforeRules() throws Exception {
        File psp = tmp.newFolder("balik-zruseno");
        fxRun(() -> window.beginSyntheticRun(psp));
        window.onValidationsCancel();
        window.completeSyntheticRun();
        waitUntil("validace zrušena", () -> !window.isValidationRunning());

        Map<String, Object> shown = fx(() -> state(window));
        assertEquals(Boolean.TRUE, shown.get("center.message"));
        assertEquals("Validace balíku zrušena.", shown.get("status.text"));
        assertEquals(Boolean.FALSE, shown.get("menu.close.disable"));

        fxRun(() -> window.closeValidation(null));
        assertLikeFresh();
    }

    /** Zrušeno během kontroly: neúplné výsledky a hláška nad nimi (noticeBar). */
    @Test
    public void closeAfterCanceledWithPartialResults() throws Exception {
        File psp = tmp.newFolder("balik-zruseno-castecne");
        fxRun(() -> window.beginSyntheticRun(psp));
        window.onInitialization(sections(), rules());
        window.onValidationsCancel();
        window.completeSyntheticRun();
        waitUntil("validace zrušena", () -> !window.isValidationRunning());

        Map<String, Object> shown = fx(() -> state(window));
        assertEquals(Boolean.TRUE, shown.get("center.results"));
        assertEquals(Boolean.TRUE, shown.get("notice.visible"));
        assertEquals(Boolean.FALSE, shown.get("menu.close.disable"));

        fxRun(() -> window.closeValidation(null));
        assertLikeFresh();
    }

    /** Chyba validace balíku (skutečný běh) z požadavku: „Validovat znovu“ je před zavřením dostupné, po něm ne. */
    @Test
    public void closeAfterFailedPackageDisablesRerun() throws Exception {
        File psp = tmp.newFolder("balik-chyba");
        ValidationRequest request = request(ValidationSource.DIRECTORY, psp);
        fxRun(() -> window.runPspDirValidation(psp, new DmfDetector.Params(), false, false, 1, request));
        waitUntil("validace skončila chybou", () -> !window.isValidationRunning());

        Map<String, Object> shown = fx(() -> state(window));
        assertEquals(Collections.singletonList("status-dot-error"), shown.get("status.dot.classes"));
        assertEquals(Boolean.TRUE, shown.get("status.dot.visible"));
        assertEquals(Boolean.TRUE, shown.get("canRerun"));
        assertEquals(Boolean.FALSE, shown.get("menu.rerun.disable"));
        assertEquals(Boolean.FALSE, shown.get("menu.close.disable"));
        assertSame(request, fx(() -> window.getLastRequest()));

        fxRun(() -> window.closeValidation(null));
        Map<String, Object> closed = assertLikeFresh();
        assertEquals(Boolean.FALSE, closed.get("canRerun"));
        assertEquals(Boolean.TRUE, closed.get("menu.rerun.disable"));
        assertEquals(Boolean.TRUE, closed.get("rerunButton.disable"));
    }

    /** Dokončená skupina (prázdný adresář) z požadavku s filtrem „jen nevalidní“: po zavření žádný režim skupiny. */
    @Test
    public void closeAfterFinishedGroup() throws Exception {
        File group = tmp.newFolder("skupina-prazdna");
        ValidationRequest request = request(ValidationSource.GROUP, group);
        fxRun(() -> window.runGroupValidation(group, new DmfDetector.Params(), false, false, 1, request));
        waitUntil("skupina dokončena", () -> !window.isValidationRunning());
        fxRun(() -> window.setGroupOnlyInvalid(true));

        Map<String, Object> shown = fx(() -> state(window));
        assertEquals(Boolean.TRUE, shown.get("groupMode"));
        assertEquals(Arrays.asList("groupSplit"), shown.get("results.children"));
        assertEquals(Boolean.FALSE, shown.get("menu.exportCsv.disable"));
        assertEquals(Boolean.TRUE, shown.get("groupOnlyInvalid"));
        assertEquals(Boolean.TRUE, shown.get("canRerun"));
        assertEquals(Boolean.FALSE, shown.get("menu.close.disable"));

        fxRun(() -> window.closeValidation(null));
        assertLikeFresh();
    }

    /**
     * Skupina s balíkem: během běhu (i po žádosti o zrušení) zavřít nejde, po zrušení ano. Balík čeká v háčku na
     * začátku validace.
     */
    @Test
    public void groupCannotBeClosedWhileRunningButAfterCancel() throws Exception {
        File group = tmp.newFolder("skupina");
        new File(group, "nk-01").mkdirs();
        CountDownLatch packageStarted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        window.setRunHook(new MainController.RunHook() {
            @Override
            public void initialized(int totalRules) {
            }

            @Override
            public void ruleFinished() {
            }

            @Override
            public void packageStarted(int position, int total) {
                packageStarted.countDown();
                await(release);
            }
        });
        fxRun(() -> window.runGroupValidation(group, new DmfDetector.Params(), false, false, 1, request(ValidationSource.GROUP, group)));
        assertTrue(packageStarted.await(10, TimeUnit.SECONDS));
        try {
            assertNotClosableWhileRunning();
            fxRun(() -> window.stopValidation(null));
            //zruseni ceka na vlakno validace
            assertNotClosableWhileRunning();
        } finally {
            release.countDown();
        }
        waitUntil("skupina zrušena", () -> !window.isValidationRunning());
        Map<String, Object> shown = fx(() -> state(window));
        assertEquals(Boolean.TRUE, shown.get("notice.visible"));
        assertEquals(Boolean.FALSE, shown.get("menu.close.disable"));

        fxRun(() -> window.closeValidation(null));
        assertLikeFresh();
    }

    /** Běžící validace balíku: položka zakázaná a akce (třeba z jiného místa) nic nezmění. */
    @Test
    public void runningPackageCannotBeClosed() throws Exception {
        File psp = tmp.newFolder("balik-bezi");
        fxRun(() -> window.beginSyntheticRun(psp));
        window.onInitialization(sections(), rules());
        waitUntil("sekce zobrazené", () -> window.sectionList.getItems() != null);
        assertNotClosableWhileRunning();

        //po skonceni uz zavrit jde
        window.onValidationsFinish(0, new HashMap<Level, Integer>(), true, 10);
        window.completeSyntheticRun();
        waitUntil("validace dokončena", () -> !window.isValidationRunning());
        assertEquals(Boolean.FALSE, fx(() -> state(window)).get("menu.close.disable"));
    }

    /** Skupina ze ZIPu: pracovní adresář s rozbalenou skupinou se při zavření smaže (jako před novou validací). */
    @Test
    public void closeAfterGroupFromZipDeletesWorkDir() throws Exception {
        File zip = new File(tmp.getRoot(), "skupina.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            //dva balíky, jeden by byl balík, ne skupina
            for (String name : new String[]{"nk-01", "nk-02"}) {
                out.putNextEntry(new ZipEntry(name + "/"));
                out.closeEntry();
                out.putNextEntry(new ZipEntry(name + "/mets.xml"));
                out.write("<mets/>".getBytes("UTF-8"));
                out.closeEntry();
            }
        }
        File unpackRoot = tmp.newFolder("rozbaleno");
        String tmpDir = System.getProperty("java.io.tmpdir");
        System.setProperty("java.io.tmpdir", unpackRoot.getAbsolutePath());
        try {
            fxRun(() -> window.runGroupValidation(zip, new DmfDetector.Params(), false, false, 1, request(ValidationSource.GROUP, zip)));
            waitUntil("skupina dokončena", () -> !window.isValidationRunning());
        } finally {
            System.setProperty("java.io.tmpdir", tmpDir);
        }
        assertTrue(fx(() -> window.describeShownResult()), fx(() -> window.isGroupMode()));
        File[] workDirs = unpackRoot.listFiles();
        assertNotNull(workDirs);
        assertEquals("pracovní adresář skupiny existuje do zavření", 1, workDirs.length);
        assertTrue(fx(() -> window.describeShownResult()).contains("groupWorkDir=" + workDirs[0].getName() + " (exists)"));

        fxRun(() -> window.closeValidation(null));
        assertLikeFresh();
        assertFalse(fx(() -> window.describeShownResult()).contains("groupWorkDir"));
        //maze se v pozadi
        long deadline = System.currentTimeMillis() + 10_000;
        while (workDirs[0].exists() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertFalse("pracovní adresář skupiny smazán", workDirs[0].exists());
    }

    /** Po zavření (po skupině) jde spustit nová validace balíku a začne čistě; „Validovat znovu“ zůstane zakázané. */
    @Test
    public void newValidationAfterClose() throws Exception {
        File group = tmp.newFolder("skupina-prazdna");
        fxRun(() -> window.runGroupValidation(group, new DmfDetector.Params(), false, false, 1, request(ValidationSource.GROUP, group)));
        waitUntil("skupina dokončena", () -> !window.isValidationRunning());
        fxRun(() -> {
            window.setGroupOnlyInvalid(true);
            window.setFilterChecks(false, true, false, true);
            window.closeValidation(null);
        });
        assertLikeFresh();

        File psp = tmp.newFolder("dalsi-balik");
        fxRun(() -> window.beginSyntheticRun(psp));
        Map<String, Object> running = fx(() -> state(window));
        assertEquals(Boolean.TRUE, running.get("running"));
        assertEquals(Boolean.TRUE, running.get("center.results"));
        assertEquals(Boolean.TRUE, running.get("header.visible"));
        assertEquals(Boolean.TRUE, running.get("progress.visible"));
        assertEquals(Boolean.TRUE, running.get("menu.close.disable"));

        window.onInitialization(sections(), rules());
        window.onValidationsFinish(0, new HashMap<Level, Integer>(), true, 10);
        window.completeSyntheticRun();
        waitUntil("validace dokončena", () -> !window.isValidationRunning());
        Map<String, Object> shown = fx(() -> state(window));
        assertEquals("Validace balíku " + psp.getAbsolutePath() + " hotova.", shown.get("status.text"));
        assertEquals(Boolean.FALSE, shown.get("groupMode"));
        assertEquals(Arrays.asList("detailPane"), shown.get("results.children"));
        assertEquals(Arrays.asList(true, true, true, false), shown.get("filters"));
        assertEquals(Boolean.FALSE, shown.get("groupOnlyInvalid"));
        assertEquals(Arrays.asList("A", "B"), fx(() -> sectionNames(window)));
        //synteticka validace nevznikla z pozadavku, skupina pred zavrenim ano: opakovat nejde nic
        assertEquals(Boolean.FALSE, shown.get("canRerun"));
        assertEquals(Boolean.TRUE, shown.get("menu.rerun.disable"));
        assertEquals(Boolean.FALSE, shown.get("menu.close.disable"));
    }

    // ===== pomucky =====

    /** Stav okna je stejný jako u čerstvého okna; při rozdílu vypíše jen lišící se položky. */
    private Map<String, Object> assertLikeFresh() throws Exception {
        Map<String, Object> now = fx(() -> state(window));
        Map<String, String> differences = new LinkedHashMap<>();
        for (String key : fresh.keySet()) {
            if (!java.util.Objects.equals(fresh.get(key), now.get(key))) {
                differences.put(key, "po startu " + fresh.get(key) + ", teď " + now.get(key));
            }
        }
        assertTrue("okno se liší od čerstvého: " + differences, differences.isEmpty());
        assertEquals(fresh.keySet(), now.keySet());
        return now;
    }

    private void assertNotClosableWhileRunning() throws Exception {
        Map<String, Object> before = fx(() -> state(window));
        assertEquals(Boolean.TRUE, before.get("running"));
        assertEquals(Boolean.TRUE, before.get("menu.close.disable"));
        assertEquals(Boolean.FALSE, before.get("canClose"));
        fxRun(() -> window.closeValidation(null));
        assertEquals("zavření během běhu nic nezmění", before, fx(() -> state(window)));
    }

    /**
     * Stav okna, který vidí uživatel na úvodní obrazovce, a stav, se kterým začne další validace: zobrazený panel,
     * lišty, stavový řádek, dostupnost menu a tlačítek, uspořádání výsledků, seznamy, výběry a filtry.
     */
    private static Map<String, Object> state(MainController c) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("center.empty", c.emptyState.isVisible());
        s.put("center.message", c.messageState.isVisible());
        s.put("center.results", c.resultsPane.isVisible());
        s.put("header.visible", c.header.isVisible());
        s.put("header.managed", c.header.isManaged());
        s.put("progress.visible", c.progressPane.isVisible());
        s.put("progress.managed", c.progressPane.isManaged());
        s.put("notice.visible", c.noticeBar.isVisible());
        s.put("notice.managed", c.noticeBar.isManaged());
        s.put("emptyFdmfInfo.visible", c.emptyFdmfInfo.isVisible());
        s.put("emptyToolsInfo.visible", c.emptyToolsInfo.isVisible());
        s.put("status.text", c.statusText.getText());
        s.put("status.dot.visible", c.statusDot.isVisible());
        List<String> dot = new ArrayList<>();
        for (String styleClass : c.statusDot.getStyleClass()) {
            if (styleClass.startsWith("status-dot-")) {
                dot.add(styleClass);
            }
        }
        s.put("status.dot.classes", dot);
        s.put("menu.new.disable", c.newValidationMenuItem.isDisable());
        s.put("menu.rerun.disable", c.rerunMenuItem.isDisable());
        s.put("menu.exportCsv.disable", c.exportCsvMenuItem.isDisable());
        s.put("menu.close.disable", c.closeValidationMenuItem.isDisable());
        s.put("menu.cancel.disable", c.cancelMenuItem.isDisable());
        s.put("menu.settings.disable", c.menuSettings.isDisable());
        s.put("menu.show.disable", c.menuShow.isDisable());
        s.put("menu.showXml.disable", c.showLogXmlMenuItem.isDisable());
        s.put("menu.showTxt.disable", c.showLogTxtMenuItem.isDisable());
        s.put("menu.revealXml.disable", c.revealLogXmlMenuItem.isDisable());
        s.put("menu.revealTxt.disable", c.revealLogTxtMenuItem.isDisable());
        s.put("rerunButton.disable", c.rerunButton.isDisable());
        s.put("exportCsvButton.disable", c.exportCsvButton.isDisable());
        List<String> children = new ArrayList<>();
        for (Node child : c.resultsPane.getChildren()) {
            children.add(child.getId());
        }
        s.put("results.children", children);
        s.put("packageBar.visible", c.packageBar.isVisible());
        s.put("packageMessage.visible", c.packageMessagePane.isVisible());
        s.put("resultsSplit.visible", c.resultsSplit.isVisible());
        s.put("groupTable.items", c.groupTable.getItems() == null ? 0 : c.groupTable.getItems().size());
        s.put("groupOnlyInvalid", c.groupOnlyInvalid.isSelected());
        s.put("groupShownText", c.groupShownText.getText());
        s.put("filters", Arrays.asList(c.filterErrors.isSelected(), c.filterWarnings.isSelected(), c.filterInfos.isSelected(),
                c.filterOnlyWithProblems.isSelected()));
        //prazdny seznam a zadny seznam vypadaji stejne (zastupny text)
        s.put("sections.items", itemCount(c.sectionList));
        s.put("rules.items", itemCount(c.ruleList));
        s.put("problems.items", itemCount(c.problemList));
        s.put("sections.placeholder", placeholderText(c.sectionList));
        s.put("rules.placeholder", placeholderText(c.ruleList));
        s.put("problems.placeholder", placeholderText(c.problemList));
        s.put("rulesHeader", c.rulesHeader.getText());
        s.put("problemsHeader", c.problemsHeader.getText());
        s.put("running", c.isValidationRunning());
        s.put("canClose", c.canCloseValidation());
        s.put("canRerun", c.canRerun());
        s.put("groupMode", c.isGroupMode());
        s.put("lastRequest", c.getLastRequest());
        s.put("shownXmlProtocol", c.shownXmlProtocol());
        return s;
    }

    private static int itemCount(ListView<?> list) {
        return list.getItems() == null ? 0 : list.getItems().size();
    }

    private static String placeholderText(ListView<?> list) {
        return list.getPlaceholder() instanceof Label ? ((Label) list.getPlaceholder()).getText() : String.valueOf(list.getPlaceholder());
    }

    private static List<String> selectedSections(MainController c) {
        List<String> names = new ArrayList<>();
        if (c.sectionList.getSelectionModel().getSelectedItem() != null) {
            names.add(c.sectionList.getSelectionModel().getSelectedItem().getName());
        }
        return names;
    }

    private static List<String> sectionNames(MainController c) {
        List<String> names = new ArrayList<>();
        c.sectionList.getItems().forEach(section -> names.add(section.getName()));
        return names;
    }

    private static List<RulesSection> sections() {
        return Arrays.asList(new RulesSection(1, "A", null), new RulesSection(2, "B", null));
    }

    private static Map<RulesSection, List<nkp.pspValidator.shared.engine.Rule>> rules() {
        Map<RulesSection, List<nkp.pspValidator.shared.engine.Rule>> rules = new HashMap<>();
        List<RulesSection> sections = sections();
        rules.put(sections.get(0), Collections.singletonList(new nkp.pspValidator.shared.engine.Rule(1, 1, "A1", null, null)));
        rules.put(sections.get(1), Collections.singletonList(new nkp.pspValidator.shared.engine.Rule(2, 1, "B1", null, null)));
        return rules;
    }

    private ValidationRequest request(ValidationSource source, File file) throws Exception {
        ConfigurationManager config = GuiTestSupport.configurationManager(tmp.newFolder());
        OutputSettings outputs = new OutputSettings(config);
        outputs.setCreateXmlLog(false);
        outputs.setCreateTxtLog(false);
        return ValidationRequest.create(source, file.getPath(), new VersionSettings(config, GuiTestSupport.registry()), outputs, null);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void waitUntil(String what, Callable<Boolean> condition) throws Exception {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            if (fx(condition)) {
                return;
            }
            Thread.sleep(20);
        }
        fail("nedočkal jsem se: " + what);
    }

    private interface FxAction {
        void run() throws Exception;
    }

    private static void fxRun(FxAction action) throws Exception {
        fx(() -> {
            action.run();
            return null;
        });
    }

    private static <T> T fx(Callable<T> callable) throws Exception {
        FutureTask<T> task = new FutureTask<>(callable);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
