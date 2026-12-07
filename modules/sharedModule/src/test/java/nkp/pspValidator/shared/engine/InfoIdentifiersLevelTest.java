package nkp.pspValidator.shared.engine;

import nkp.pspValidator.shared.Dmf;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

/**
 * Issue #250: pravidlo INFO_IDENTIFIERS_MATCH_TOP_LEVEL_MODS_IDENTIFIERS hlasi identifikator z INFO, ktery na nejvyssi
 * urovni MODS neni, ve fDMF periodical_2.0 a monograph_2.0 az 2.2 jako WARNING (DMF si u titleid protireci), v ostatnich
 * fDMF jako ERROR. Funkce checkInfoFileIdentifiersMatchTopLevelModsIdentifiers typ identifikatoru neresi.
 * <p>
 * Balicek src/test/resources/periodical_1.7.1/df53c210-d3f7-11e6-a1de-001018b3eb4c ma v INFO titleid ccnb a urnnbn,
 * MODS titulu (MODSMD_TITLE_0001) ma jen barCode, uuid a oclc: oba identifikatory z INFO jsou tedy neshoda (urnnbn je
 * pripad z issue, URN:NBN ma az cislo). Ostatni hlasky balicku (vynucena jina verze DMF nez 1.7.1) se nekontroluji.
 */
public class InfoIdentifiersLevelTest {

    private static final String RULE = "INFO_IDENTIFIERS_MATCH_TOP_LEVEL_MODS_IDENTIFIERS";
    private static final File PERIODICAL = new File("src/test/resources/periodical_1.7.1/df53c210-d3f7-11e6-a1de-001018b3eb4c");
    private static final Set<String> WARNING_FDMF = new TreeSet<>(Arrays.asList(
            "monograph_2.0", "monograph_2.1", "monograph_2.2", "periodical_2.0"));
    private static final Pattern RULE_BLOCK = Pattern.compile(
            "<rule name=\"" + RULE + "\">(.*?)</rule>", Pattern.DOTALL);
    private static final Pattern LEVEL_PARAM = Pattern.compile(
            "<value name=\"level\" type=\"LEVEL\">\\s*(\\w+)\\s*</value>");

    private static List<String> expectedProblems(String level) {
        String suffix = "' není přítomen mezi identifikátory z top-level MODS záznamu ";
        return Arrays.asList(
                level + ": identifikátor z INFO souboru 'ccnb:cnb001242968" + suffix,
                level + ": identifikátor z INFO souboru 'urnnbn:urn:nbn:cz:nk-0032ps" + suffix);
    }

    @Test
    public void periodical20ReportsMismatchAsWarning() throws Exception {
        String log = FdmfTestSupport.run(new Dmf(Dmf.Type.PERIODICAL, "2.0"), PERIODICAL);
        assertEquals(expectedProblems("WARNING"), RepoPackagesSupport.problemsOfRule(log, RULE));
    }

    @Test
    public void periodical21ReportsMismatchAsError() throws Exception {
        String log = FdmfTestSupport.run(new Dmf(Dmf.Type.PERIODICAL, "2.1"), PERIODICAL);
        assertEquals(expectedProblems("ERROR"), RepoPackagesSupport.problemsOfRule(log, RULE));
    }

    /**
     * Uroven WARNING je nastavena prave v periodical_2.0 a monograph_2.0 az 2.2; ostatni fDMF s pravidlem parametr
     * level nemaji (plati vychozi ERROR).
     */
    @Test
    public void warningLevelOnlyInFdmfWithContradictoryDmf() throws Exception {
        Set<String> withRule = new TreeSet<>();
        Set<String> withWarning = new TreeSet<>();
        for (File dir : FdmfTestSupport.fdmfDirs()) {
            String rules = new String(Files.readAllBytes(new File(dir, "rules.xml").toPath()), StandardCharsets.UTF_8);
            Matcher block = RULE_BLOCK.matcher(rules);
            if (!block.find()) {
                continue;
            }
            withRule.add(dir.getName());
            String ruleContent = block.group(1);
            assertFalse(dir.getName() + ": pravidlo dvakrat", block.find());
            Matcher level = LEVEL_PARAM.matcher(ruleContent);
            if (level.find()) {
                assertEquals(dir.getName(), "WARNING", level.group(1));
                withWarning.add(dir.getName());
            }
        }
        assertEquals(WARNING_FDMF, withWarning);
        // pravidlo maji monografie a periodika od 2.0, e-publikace 3.1/2.6/1.3, zvuk, datove disky a jednotky fondu
        assertEquals(21, withRule.size());
        assertTrue(withRule.containsAll(Arrays.asList("monograph_2.3", "periodical_2.1", "periodical_2.2")));
    }
}
