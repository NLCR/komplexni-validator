package nkp.pspValidator.shared.engine.validationFunctions;

import nkp.pspValidator.shared.engine.Engine;
import nkp.pspValidator.shared.engine.Level;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Issue #277: vycet skupin mets:fileGrp predava funkci fDMF. Ocekavani vychazi z textu DMF, ne z kodu:
 * DMF Datove disky 0.1 (kap. 7.5.1) predepisuje sest skupin ISOIMGGRP/isoimage, MC_IMGGRP/master, UC_IMGGRP/user,
 * ALTOGRP/layout, TXTGRP/text, TECHMDGRP/technical metadata; DMF Monografie a Periodika pet skupin
 * MC_IMGGRP/Images, UC_IMGGRP/Images, ALTOGRP/Layout, TXTGRP/Text, TECHMDGRP/Technical Metadata.
 */
public class VfCheckPrimaryMetsFilesecContainsAllFilegroupsTest {

    private static final List<String> DISC_IDS = Arrays.asList("ISOIMGGRP", "MC_IMGGRP", "UC_IMGGRP", "ALTOGRP", "TXTGRP", "TECHMDGRP");
    private static final List<String> DISC_USES = Arrays.asList("isoimage", "master", "user", "layout", "text", "technical metadata");
    private static final List<String> MONO_IDS = Arrays.asList("MC_IMGGRP", "UC_IMGGRP", "ALTOGRP", "TXTGRP", "TECHMDGRP");
    private static final List<String> MONO_USES = Arrays.asList("Images", "Images", "Layout", "Text", "Technical Metadata");
    private static final List<String> NONE = Collections.emptyList();

    private static Engine engine;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @BeforeClass
    public static void setup() {
        engine = new Engine(null);
        engine.defineNamespace("mets", "http://www.loc.gov/METS/");
    }

    /**
     * @param groups dvojice ID, USE; ID null = fileGrp bez atributu ID
     */
    private File mets(String... groups) throws Exception {
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<mets:mets xmlns:mets=\"http://www.loc.gov/METS/\"><mets:fileSec>\n");
        for (int i = 0; i < groups.length; i += 2) {
            xml.append("<mets:fileGrp");
            if (groups[i] != null) {
                xml.append(" ID=\"").append(groups[i]).append("\"");
            }
            xml.append(" USE=\"").append(groups[i + 1]).append("\"/>\n");
        }
        xml.append("</mets:fileSec></mets:mets>\n");
        File file = tmp.newFile();
        Files.write(file.toPath(), xml.toString().getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private ValidationResult validate(File mets, List<String> ids, List<String> uses, List<String> optionalIds, List<String> optionalUses, Level useLevel) {
        return new VfCheckPrimaryMetsFilesecContainsAllFilegroups("checkPrimaryMetsFilesecContainsAllFilegroups", engine)
                .validate(mets, ids, uses, optionalIds, optionalUses, useLevel);
    }

    private ValidationResult validateDisc(File mets) {
        return validate(mets, DISC_IDS, DISC_USES, NONE, NONE, Level.ERROR);
    }

    private void assertProblem(ValidationResult result, int index, Level level, String messagePart) {
        ValidationProblem problem = result.getProblems().get(index);
        assertEquals(problem.getFullMessage(), level, problem.getLevel());
        assertTrue("hláška '" + problem.getFullMessage() + "' neobsahuje '" + messagePart + "'", problem.getFullMessage().contains(messagePart));
    }

    @Test
    public void dataDiscByDmfHasNoProblems() throws Exception {
        ValidationResult result = validateDisc(mets("ISOIMGGRP", "isoimage", "MC_IMGGRP", "master", "UC_IMGGRP", "user",
                "ALTOGRP", "layout", "TXTGRP", "text", "TECHMDGRP", "technical metadata"));
        assertFalse(result.hasProblems());
    }

    /**
     * Poradi skupin v souboru DMF nepredepisuje.
     */
    @Test
    public void orderOfGroupsDoesNotMatter() throws Exception {
        ValidationResult result = validateDisc(mets("TECHMDGRP", "technical metadata", "TXTGRP", "text", "ALTOGRP", "layout",
                "UC_IMGGRP", "user", "MC_IMGGRP", "master", "ISOIMGGRP", "isoimage"));
        assertFalse(result.hasProblems());
    }

    /**
     * Balik z issue #277: sest skupin vcetne ISOIMGGRP, ale hodnoty USE monografii. Driv "6 namisto 5", nove pet hlasek
     * o hodnote USE a zadna o poctu ani o ISOIMGGRP.
     */
    @Test
    public void packageFromIssue277HasWrongUseInFiveGroups() throws Exception {
        ValidationResult result = validateDisc(mets("MC_IMGGRP", "Images", "UC_IMGGRP", "Images", "ALTOGRP", "Layout",
                "TXTGRP", "Text", "ISOIMGGRP", "isoimage", "TECHMDGRP", "Technical Metadata"));
        assertEquals(5, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "ID=\"MC_IMGGRP\" obsahuje nepovolenou hodnotu atributu USE: 'Images' namísto očekávané 'master'");
        assertProblem(result, 1, Level.ERROR, "ID=\"UC_IMGGRP\" obsahuje nepovolenou hodnotu atributu USE: 'Images' namísto očekávané 'user'");
        assertProblem(result, 2, Level.ERROR, "ID=\"ALTOGRP\" obsahuje nepovolenou hodnotu atributu USE: 'Layout' namísto očekávané 'layout'");
        assertProblem(result, 3, Level.ERROR, "ID=\"TXTGRP\" obsahuje nepovolenou hodnotu atributu USE: 'Text' namísto očekávané 'text'");
        assertProblem(result, 4, Level.ERROR, "ID=\"TECHMDGRP\" obsahuje nepovolenou hodnotu atributu USE: 'Technical Metadata' namísto očekávané 'technical metadata'");
    }

    @Test
    public void missingIsoGroupIsError() throws Exception {
        ValidationResult result = validateDisc(mets("MC_IMGGRP", "master", "UC_IMGGRP", "user",
                "ALTOGRP", "layout", "TXTGRP", "text", "TECHMDGRP", "technical metadata"));
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "nenalezen element mets:fileGrp s atributem ID=\"ISOIMGGRP\"");
    }

    @Test
    public void emptyFileSecReportsEveryMandatoryGroup() throws Exception {
        ValidationResult result = validateDisc(mets());
        assertEquals(6, result.getProblems().size());
        for (int i = 0; i < 6; i++) {
            assertProblem(result, i, Level.ERROR, "nenalezen element mets:fileGrp s atributem ID=\"" + DISC_IDS.get(i) + "\"");
        }
    }

    @Test
    public void unknownGroupIsError() throws Exception {
        ValidationResult result = validateDisc(mets("ISOIMGGRP", "isoimage", "MC_IMGGRP", "master", "UC_IMGGRP", "user",
                "ALTOGRP", "layout", "TXTGRP", "text", "TECHMDGRP", "technical metadata", "PDFGRP", "master"));
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "neočekávaný element mets:fileGrp s atributem ID=\"PDFGRP\"");
    }

    @Test
    public void groupWithoutIdIsError() throws Exception {
        ValidationResult result = validateDisc(mets("ISOIMGGRP", "isoimage", "MC_IMGGRP", "master", "UC_IMGGRP", "user",
                "ALTOGRP", "layout", "TXTGRP", "text", "TECHMDGRP", "technical metadata", null, "master"));
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "neočekávaný element mets:fileGrp bez atributu ID");
    }

    @Test
    public void repeatedGroupIsError() throws Exception {
        ValidationResult result = validateDisc(mets("ISOIMGGRP", "isoimage", "ISOIMGGRP", "isoimage", "MC_IMGGRP", "master",
                "UC_IMGGRP", "user", "ALTOGRP", "layout", "TXTGRP", "text", "TECHMDGRP", "technical metadata"));
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "ID=\"ISOIMGGRP\" se vyskytuje vícekrát (2)");
    }

    /**
     * Hodnota USE se porovnava presne, vcetne velikosti pismen ("Master" neni "master").
     */
    @Test
    public void useIsCaseSensitive() throws Exception {
        ValidationResult result = validateDisc(mets("ISOIMGGRP", "isoimage", "MC_IMGGRP", "Master", "UC_IMGGRP", "user",
                "ALTOGRP", "layout", "TXTGRP", "text", "TECHMDGRP", "technical metadata"));
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "'Master' namísto očekávané 'master'");
    }

    /**
     * use_level meni jen uroven hlasky o hodnote USE; chybejici a nadbytecna skupina zustava chybou.
     */
    @Test
    public void useLevelAffectsOnlyUseMismatch() throws Exception {
        File mets = mets("MC_IMGGRP", "Images", "UC_IMGGRP", "user", "ALTOGRP", "layout", "TXTGRP", "text",
                "TECHMDGRP", "technical metadata", "PDFGRP", "master");
        ValidationResult result = validate(mets, DISC_IDS, DISC_USES, NONE, NONE, Level.WARNING);
        assertEquals(3, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "nenalezen element mets:fileGrp s atributem ID=\"ISOIMGGRP\"");
        assertProblem(result, 1, Level.WARNING, "ID=\"MC_IMGGRP\" obsahuje nepovolenou hodnotu atributu USE");
        assertProblem(result, 2, Level.ERROR, "neočekávaný element mets:fileGrp s atributem ID=\"PDFGRP\"");
    }

    @Test
    public void monographByDmfHasNoProblems() throws Exception {
        ValidationResult result = validate(mets("MC_IMGGRP", "Images", "UC_IMGGRP", "Images", "ALTOGRP", "Layout",
                "TXTGRP", "Text", "TECHMDGRP", "Technical Metadata"), MONO_IDS, MONO_USES, NONE, NONE, Level.ERROR);
        assertFalse(result.hasProblems());
    }

    /**
     * Vycet monografii skupinu ISO obrazu nezna: datovy disk podle DMF u nej neprojde (jina USE a skupina navic).
     */
    @Test
    public void monographListRejectsDataDisc() throws Exception {
        ValidationResult result = validate(mets("ISOIMGGRP", "isoimage", "MC_IMGGRP", "Images", "UC_IMGGRP", "Images",
                "ALTOGRP", "Layout", "TXTGRP", "Text", "TECHMDGRP", "Technical Metadata"), MONO_IDS, MONO_USES, NONE, NONE, Level.ERROR);
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "neočekávaný element mets:fileGrp s atributem ID=\"ISOIMGGRP\"");
    }

    @Test
    public void monographMissingTextGroupIsError() throws Exception {
        ValidationResult result = validate(mets("MC_IMGGRP", "Images", "UC_IMGGRP", "Images", "ALTOGRP", "Layout",
                "TECHMDGRP", "Technical Metadata"), MONO_IDS, MONO_USES, NONE, NONE, Level.ERROR);
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "nenalezen element mets:fileGrp s atributem ID=\"TXTGRP\"");
    }

    /**
     * Nepovinna skupina (zvuk: MC_AUDIOGRP, slozka mastercopy_audio ma v DMF povinnost ANO/NE) smi chybet.
     */
    @Test
    public void optionalGroupMayBeMissing() throws Exception {
        ValidationResult result = validate(mets("SA_AUDIOGRP", "source", "UC_AUDIOGRP", "user"),
                Arrays.asList("SA_AUDIOGRP", "UC_AUDIOGRP"), Arrays.asList("source", "user"),
                Collections.singletonList("MC_AUDIOGRP"), Collections.singletonList("master"), Level.ERROR);
        assertFalse(result.hasProblems());
    }

    @Test
    public void optionalGroupMayBePresent() throws Exception {
        ValidationResult result = validate(mets("SA_AUDIOGRP", "source", "MC_AUDIOGRP", "master", "UC_AUDIOGRP", "user"),
                Arrays.asList("SA_AUDIOGRP", "UC_AUDIOGRP"), Arrays.asList("source", "user"),
                Collections.singletonList("MC_AUDIOGRP"), Collections.singletonList("master"), Level.ERROR);
        assertFalse(result.hasProblems());
    }

    @Test
    public void optionalGroupWithWrongUseIsReported() throws Exception {
        ValidationResult result = validate(mets("SA_AUDIOGRP", "source", "MC_AUDIOGRP", "Images", "UC_AUDIOGRP", "user"),
                Arrays.asList("SA_AUDIOGRP", "UC_AUDIOGRP"), Arrays.asList("source", "user"),
                Collections.singletonList("MC_AUDIOGRP"), Collections.singletonList("master"), Level.ERROR);
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "ID=\"MC_AUDIOGRP\" obsahuje nepovolenou hodnotu atributu USE: 'Images' namísto očekávané 'master'");
    }

    /**
     * Chyba konfigurace fDMF: ke kazdemu ID musi byt prave jedna hodnota USE. Soubor se pak nekontroluje.
     */
    @Test
    public void listsOfDifferentLengthAreConfigurationError() throws Exception {
        ValidationResult result = validate(mets(), DISC_IDS, DISC_USES.subList(0, 5), NONE, NONE, Level.ERROR);
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "'filegroup_ids' (6 položek) a 'filegroup_uses' (5 položek) musí mít stejný počet položek");
    }

    @Test
    public void optionalListsOfDifferentLengthAreConfigurationError() throws Exception {
        ValidationResult result = validate(mets(), DISC_IDS, DISC_USES, Collections.singletonList("MC_AUDIOGRP"), NONE, Level.ERROR);
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "'optional_filegroup_ids' (1 položek) a 'optional_filegroup_uses' (0 položek) musí mít stejný počet položek");
    }

    @Test
    public void groupListedTwiceIsConfigurationError() throws Exception {
        ValidationResult result = validate(mets(), DISC_IDS, DISC_USES,
                Collections.singletonList("ISOIMGGRP"), Collections.singletonList("isoimage"), Level.ERROR);
        assertEquals(1, result.getProblems().size());
        assertProblem(result, 0, Level.ERROR, "skupina s ID=\"ISOIMGGRP\" je ve výčtu skupin mets:fileGrp uvedena vícekrát");
    }
}
