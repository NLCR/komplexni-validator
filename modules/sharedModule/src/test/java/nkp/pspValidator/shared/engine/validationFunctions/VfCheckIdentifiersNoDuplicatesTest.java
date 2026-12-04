package nkp.pspValidator.shared.engine.validationFunctions;

import nkp.pspValidator.shared.engine.Engine;
import nkp.pspValidator.shared.engine.types.Identifier;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class VfCheckIdentifiersNoDuplicatesTest {

    private static final String VF_NAME = "checkIdentifiersNoDuplicates";

    private static Engine engine;

    @BeforeClass
    public static void setup() {
        engine = new Engine(null);
    }

    private ValidationResult validate(List<Identifier> ids, List<String> ignoredTypes) {
        VfCheckIdentifiersNoDuplicates vf = new VfCheckIdentifiersNoDuplicates(VF_NAME, engine);
        return vf.validate(Collections.singletonList(ids), ignoredTypes);
    }

    @Test
    public void noDuplicates() {
        List<Identifier> ids = Arrays.asList(
                new Identifier("uuid", "a"), new Identifier("uuid", "b"), new Identifier("urnnbn", "a"));
        assertFalse(validate(ids, Collections.emptyList()).hasProblems());
    }

    @Test
    public void duplicateOfFirstValue() {
        List<Identifier> ids = Arrays.asList(
                new Identifier("uuid", "a"), new Identifier("uuid", "b"), new Identifier("uuid", "a"));
        assertEquals(1, validate(ids, Collections.emptyList()).getProblems().size());
    }

    /**
     * Duplicita jine nez prvni hodnoty daneho typu (uuid A, B, B); puvodni implementace ji neodhalila.
     */
    @Test
    public void duplicateOfLaterValue() {
        List<Identifier> ids = Arrays.asList(
                new Identifier("uuid", "a"), new Identifier("uuid", "b"), new Identifier("uuid", "b"));
        assertEquals(1, validate(ids, Collections.emptyList()).getProblems().size());
    }

    @Test
    public void sameValueDifferentTypeIsNotDuplicate() {
        List<Identifier> ids = Arrays.asList(new Identifier("uuid", "a"), new Identifier("sysno", "a"));
        assertFalse(validate(ids, Collections.emptyList()).hasProblems());
    }

    @Test
    public void ignoredTypeNotChecked() {
        List<Identifier> ids = Arrays.asList(new Identifier("uuid", "a"), new Identifier("uuid", "a"));
        assertFalse(validate(ids, Collections.singletonList("uuid")).hasProblems());
    }

    @Test
    public void tripleDuplicateReportedTwice() {
        List<Identifier> ids = Arrays.asList(
                new Identifier("uuid", "a"), new Identifier("uuid", "a"), new Identifier("uuid", "a"));
        assertEquals(2, validate(ids, Collections.emptyList()).getProblems().size());
    }

    /**
     * Uroven hlasky: vychozi ERROR (issue #224), volitelny parametr level ji zmeni.
     */
    @Test
    public void levelIsErrorByDefaultAndConfigurable() {
        List<Identifier> ids = Arrays.asList(new Identifier("uuid", "a"), new Identifier("uuid", "a"));
        assertEquals(nkp.pspValidator.shared.engine.Level.ERROR, validate(ids, Collections.emptyList()).getProblems().get(0).getLevel());
        VfCheckIdentifiersNoDuplicates vf = new VfCheckIdentifiersNoDuplicates(VF_NAME, engine);
        ValidationResult result = vf.validate(Collections.singletonList(ids), Collections.emptyList(), nkp.pspValidator.shared.engine.Level.WARNING);
        assertEquals(1, result.getProblems().size());
        assertEquals(nkp.pspValidator.shared.engine.Level.WARNING, result.getProblems().get(0).getLevel());
    }

    /**
     * Duplicitni identifikatory napric zaznamy jsou ve vsech fDMF chyba (vychozi ERROR funkce, issue #224): zadne
     * fDMF parametr level nenastavuje. U e-publikaci se do 3.0-beta drzelo WARNING jako ve Validatoru e-publikaci,
     * zruseno na zadost NK (issue #275).
     */
    @Test
    public void noFdmfChangesLevelOfDuplicateIdentifiers() throws Exception {
        java.io.File fdmfDir = new java.io.File("src/main/resources/nkp/pspValidator/shared/validatorConfig/fDMF");
        java.util.regex.Pattern callWithLevel = java.util.regex.Pattern.compile(
                "<validation functionName=\"checkIdentifiersNoDuplicates\">\\s*<params>(?:(?!</validation>).)*?<value name=\"level\"", java.util.regex.Pattern.DOTALL);
        java.io.File[] dirs = fdmfDir.listFiles(java.io.File::isDirectory);
        assertEquals(39, dirs.length);
        for (java.io.File dir : dirs) {
            String rules = new String(java.nio.file.Files.readAllBytes(new java.io.File(dir, "rules.xml").toPath()), java.nio.charset.StandardCharsets.UTF_8);
            assertFalse(dir.getName(), callWithLevel.matcher(rules).find());
        }
        // e-publikace kontrolu maji, pro MODS i pro DC
        for (String name : new String[]{"emonograph_2.3", "emonograph_2.4", "emonograph_3.0", "emonograph_3.1",
                "eperiodical_2.3", "eperiodical_2.4", "eperiodical_2.5", "eperiodical_2.6", "composed_perio_1.3"}) {
            String rules = new String(java.nio.file.Files.readAllBytes(new java.io.File(fdmfDir, name + "/rules.xml").toPath()), java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(name, 2, rules.split("functionName=\"checkIdentifiersNoDuplicates\"", -1).length - 1);
        }
    }
}
