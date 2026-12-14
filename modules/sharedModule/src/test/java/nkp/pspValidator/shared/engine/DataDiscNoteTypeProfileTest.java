package nkp.pspValidator.shared.engine;

import nkp.pspValidator.shared.XmlUtils;
import nkp.pspValidator.shared.engine.validationFunctions.ValidationProblem;
import nkp.pspValidator.shared.engine.validationFunctions.ValidationResult;
import nkp.pspValidator.shared.metadataProfile.DictionaryManager;
import nkp.pspValidator.shared.metadataProfile.MetadataProfile;
import nkp.pspValidator.shared.metadataProfile.MetadataProfileParser;
import nkp.pspValidator.shared.metadataProfile.MetadataProfileValidator;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #253: atribut type elementu mods:note v bibliografickych profilech datovych disku.
 * <p>
 * Ocekavani vychazi z DMF Datove disky 0.1, ne z profilu. DMF u {@code <note>} (povinnost atributu type MA) uvadi:
 * <ul>
 * <li>uroven kolekce dat (kap. 7.3.1): pole 538 "system details", 546 "language", 561 "ownership",
 * 562 "version identification", 245 "statement of responsibility";</li>
 * <li>uroven disku (kap. 7.3.2): pole 561 "ownership", 562 "version identification", 245 "statement of responsibility".</li>
 * </ul>
 * Poznamka slouzi i pro dalsi pole 5XX, ke kterym DMF typ neprirazuje; jina hodnota je proto varovani, ne chyba
 * (rozhodnuti 14. 12. 2026). Profily mely "identification" misto "version identification".
 * <p>
 * Zaznam obsahuje jen mods:note, ostatni hlasky profilu (chybejici povinne elementy) se nesleduji.
 */
public class DataDiscNoteTypeProfileTest {

    private static final List<String> COLLECTION_PROFILES = Arrays.asList("datacollection_rda", "datacollection_aacr2");
    private static final List<String> DISC_PROFILES = Arrays.asList("disc_rda", "disc_aacr2");

    private static final List<String> COLLECTION_TYPES_BY_DMF = Arrays.asList(
            "system details", "language", "ownership", "version identification", "statement of responsibility");
    private static final List<String> DISC_TYPES_BY_DMF = Arrays.asList(
            "ownership", "version identification", "statement of responsibility");

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    /**
     * @param noteAttributes atributy elementu mods:note vcetne uvodni mezery, napr. {@code  type="ownership"}
     * @return hlasky profilu, ktere se tykaji elementu mods:note, ve tvaru "UROVEN: text"
     */
    private List<String> noteProblems(String profile, String noteAttributes) throws Exception {
        File configDir = FdmfTestSupport.VALIDATOR_CONFIG_DIR;
        File profileFile = new File(configDir, "fDMF/data_disc_0.1/biblioProfiles/mods/" + profile + ".xml");
        MetadataProfileParser parser = new MetadataProfileParser(new DictionaryManager(new File(configDir, "dictionaries")));
        MetadataProfile metadataProfile = parser.parseProfile(profileFile);
        String mods = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<mods:mods xmlns:mods=\"http://www.loc.gov/mods/v3\">\n"
                + "  <mods:note" + noteAttributes + ">Poznámka</mods:note>\n"
                + "</mods:mods>\n";
        File file = tmp.newFile();
        Files.write(file.toPath(), mods.getBytes(StandardCharsets.UTF_8));
        Document doc = XmlUtils.buildDocumentFromFile(file, true);
        ValidationResult result = new ValidationResult();
        MetadataProfileValidator.validate(metadataProfile, file, doc, result, "MODSMD_TEST");
        List<String> found = new ArrayList<>();
        for (ValidationProblem problem : result.getProblems()) {
            if (problem.getFullMessage().contains("mods:note")) {
                found.add(problem.getLevel() + ": " + problem.getFullMessage());
            }
        }
        return found;
    }

    private void assertNoNoteProblem(String profile, String noteAttributes) throws Exception {
        List<String> problems = noteProblems(profile, noteAttributes);
        assertTrue(profile + ", mods:note" + noteAttributes + ": " + problems, problems.isEmpty());
    }

    private void assertSingleWarning(String profile, String type) throws Exception {
        List<String> problems = noteProblems(profile, " type=\"" + type + "\"");
        assertEquals(profile + ", type=" + type + ": " + problems, 1, problems.size());
        assertTrue(problems.get(0), problems.get(0).startsWith("WARNING: "));
        assertTrue(problems.get(0), problems.get(0).contains("@type") && problems.get(0).contains("'" + type + "'"));
    }

    @Test
    public void collectionAcceptsTypesListedByDmf() throws Exception {
        for (String profile : COLLECTION_PROFILES) {
            for (String type : COLLECTION_TYPES_BY_DMF) {
                assertNoNoteProblem(profile, " type=\"" + type + "\"");
            }
        }
    }

    @Test
    public void discAcceptsTypesListedByDmf() throws Exception {
        for (String profile : DISC_PROFILES) {
            for (String type : DISC_TYPES_BY_DMF) {
                assertNoNoteProblem(profile, " type=\"" + type + "\"");
            }
        }
    }

    /**
     * Atribut type ma v DMF povinnost MA (povinny, je-li k dispozici): poznamka bez nej neni chyba ani varovani,
     * validator na chybejici doporuceny atribut jen upozorni hlaskou INFO.
     */
    @Test
    public void noteWithoutTypeIsOnlyInfo() throws Exception {
        List<String> profiles = new ArrayList<>(COLLECTION_PROFILES);
        profiles.addAll(DISC_PROFILES);
        for (String profile : profiles) {
            List<String> problems = noteProblems(profile, "");
            assertEquals(profile + ": " + problems, 1, problems.size());
            assertTrue(problems.get(0), problems.get(0).startsWith("INFO: "));
            assertTrue(problems.get(0), problems.get(0).contains("nenalezen doporučený atribut 'type'"));
        }
    }

    /**
     * Pripad z issue #253: "system details" (pole 538) na urovni disku, kde ho DMF nejmenuje. Varovani, ne chyba.
     */
    @Test
    public void discWarnsOnSystemDetails() throws Exception {
        for (String profile : DISC_PROFILES) {
            assertSingleWarning(profile, "system details");
        }
    }

    /**
     * Hodnota mimo DMF je varovani na obou urovnich. Patri sem i "identification", kterou profily do 3.0-beta2
     * ocekavaly misto "version identification".
     */
    @Test
    public void unlistedTypeIsWarning() throws Exception {
        for (String profile : COLLECTION_PROFILES) {
            assertSingleWarning(profile, "identification");
            assertSingleWarning(profile, "bibliography");
        }
        for (String profile : DISC_PROFILES) {
            assertSingleWarning(profile, "identification");
            assertSingleWarning(profile, "bibliography");
        }
    }

    /**
     * Porovnani je presne: jina velikost pismen neni hodnota z DMF.
     */
    @Test
    public void typeIsCaseSensitive() throws Exception {
        assertSingleWarning("disc_rda", "Ownership");
        assertSingleWarning("datacollection_rda", "System details");
    }
}
