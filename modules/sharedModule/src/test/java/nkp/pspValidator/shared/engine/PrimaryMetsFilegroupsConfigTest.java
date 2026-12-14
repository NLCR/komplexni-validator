package nkp.pspValidator.shared.engine;

import nkp.pspValidator.shared.Dmf;
import nkp.pspValidator.shared.DmfDetector;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #277: skupiny mets:fileGrp hlavniho METS predava pravidlu PRIMARY-METS_FILESEC_ALL_FILEGROUPS_PRESENT kazde fDMF.
 * Test hlida (1) vycet v konfiguraci vsech fDMF, kde je pravidlo aktivni, a (2) chovani pravidla u datovych disku nad
 * syntetickym balickem. Ocekavane hodnoty jsou opsane z DMF, ne z konfigurace:
 * DMF Monografie 1.0 az 2.4 a Periodika 1.4 az 2.3 (kapitola fileSec hlavniho METS; Jednotky fondu 0.1 a 0.2 na ni odkazuji)
 * a DMF Datove disky 0.1, kap. 7.5.1.
 */
public class PrimaryMetsFilegroupsConfigTest {

    private static final String RULE = "PRIMARY-METS_FILESEC_ALL_FILEGROUPS_PRESENT";
    private static final File SAMPLE = new File("src/test/resources/data_disc_0.1/filegroups/nk-00028d");

    private static final List<String> MONO_IDS = Arrays.asList("MC_IMGGRP", "UC_IMGGRP", "ALTOGRP", "TXTGRP", "TECHMDGRP");
    private static final List<String> MONO_USES = Arrays.asList("Images", "Images", "Layout", "Text", "Technical Metadata");
    private static final List<String> DISC_IDS = Arrays.asList("ISOIMGGRP", "MC_IMGGRP", "UC_IMGGRP", "ALTOGRP", "TXTGRP", "TECHMDGRP");
    private static final List<String> DISC_USES = Arrays.asList("isoimage", "master", "user", "layout", "text", "technical metadata");

    // fDMF, kde je pravidlo aktivni (ve zvukovych je cela sekce zakomentovana, e-publikace pravidlo nemaji)
    private static final List<String> MONO_LIKE_FDMFS = Arrays.asList(
            "monograph_1.0", "monograph_1.2", "monograph_1.3", "monograph_1.3.1", "monograph_1.3.2", "monograph_1.4",
            "monograph_2.0", "monograph_2.1", "monograph_2.2", "monograph_2.3",
            "periodical_1.4", "periodical_1.6", "periodical_1.7", "periodical_1.7.1", "periodical_1.8", "periodical_1.9",
            "periodical_2.0", "periodical_2.1", "periodical_2.2",
            "fund_unit_0.1", "fund_unit_0.2");

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    // ---- konfigurace ----

    private Element ruleValidation(String fdmf) throws Exception {
        File rules = new File(FdmfTestSupport.VALIDATOR_CONFIG_DIR, "fDMF/" + fdmf + "/rules.xml");
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(rules);
        NodeList ruleEls = doc.getElementsByTagName("rule");
        Element found = null;
        for (int i = 0; i < ruleEls.getLength(); i++) {
            Element ruleEl = (Element) ruleEls.item(i);
            if (RULE.equals(ruleEl.getAttribute("name"))) {
                assertTrue(fdmf + ": pravidlo " + RULE + " je v rules.xml vícekrát", found == null);
                found = ruleEl;
            }
        }
        assertTrue(fdmf + ": pravidlo " + RULE + " není v rules.xml aktivní", found != null);
        Element validationEl = (Element) found.getElementsByTagName("validation").item(0);
        assertEquals(fdmf, "checkPrimaryMetsFilesecContainsAllFilegroups", validationEl.getAttribute("functionName"));
        return validationEl;
    }

    /**
     * @return hodnoty seznamu daneho parametru, null kdyz parametr v pravidle neni
     */
    private List<String> listParam(Element validationEl, String name) {
        NodeList valueEls = validationEl.getElementsByTagName("value");
        for (int i = 0; i < valueEls.getLength(); i++) {
            Element valueEl = (Element) valueEls.item(i);
            if (name.equals(valueEl.getAttribute("name"))) {
                List<String> values = new ArrayList<>();
                NodeList itemEls = valueEl.getElementsByTagName("value");
                for (int j = 0; j < itemEls.getLength(); j++) {
                    values.add(itemEls.item(j).getTextContent());
                }
                return values;
            }
        }
        return null;
    }

    private String scalarParam(Element validationEl, String name) {
        NodeList valueEls = validationEl.getElementsByTagName("value");
        for (int i = 0; i < valueEls.getLength(); i++) {
            Element valueEl = (Element) valueEls.item(i);
            if (name.equals(valueEl.getAttribute("name"))) {
                return valueEl.getTextContent().trim();
            }
        }
        return null;
    }

    @Test
    public void monographsPeriodicalsAndFundUnitsListFiveGroupsByDmf() throws Exception {
        assertEquals(21, MONO_LIKE_FDMFS.size());
        for (String fdmf : MONO_LIKE_FDMFS) {
            Element validationEl = ruleValidation(fdmf);
            assertEquals(fdmf, MONO_IDS, listParam(validationEl, "filegroup_ids"));
            assertEquals(fdmf, MONO_USES, listParam(validationEl, "filegroup_uses"));
            assertEquals(fdmf, null, listParam(validationEl, "optional_filegroup_ids"));
            assertEquals(fdmf, null, listParam(validationEl, "optional_filegroup_uses"));
            // bez use_level plati vychozi ERROR
            assertEquals(fdmf, null, scalarParam(validationEl, "use_level"));
        }
    }

    @Test
    public void dataDiscListsSixGroupsByDmf() throws Exception {
        Element validationEl = ruleValidation("data_disc_0.1");
        assertEquals(DISC_IDS, listParam(validationEl, "filegroup_ids"));
        assertEquals(DISC_USES, listParam(validationEl, "filegroup_uses"));
        assertEquals(null, listParam(validationEl, "optional_filegroup_ids"));
        assertEquals(null, listParam(validationEl, "optional_filegroup_uses"));
        assertEquals("ERROR", scalarParam(validationEl, "use_level"));
    }

    // ---- pravidlo nad balickem datoveho disku ----

    /**
     * @return radky logu patrici pravidlu: prvni je souhrn ("Pravidlo ...: N problémů ..."), dalsi popis a hlasky
     */
    private List<String> ruleLines(File pspDir) throws Exception {
        Dmf dmf = new DmfDetector().resolveDmf(pspDir, new DmfDetector.Params());
        assertTrue("ocekavan typ DATA_DISC", dmf.getType() == Dmf.Type.DATA_DISC);
        String log = FdmfTestSupport.run(dmf, pspDir);
        List<String> lines = new ArrayList<>();
        boolean inRule = false;
        // na Windows konci radky logu znaky CR LF
        for (String line : log.split("\r?\n")) {
            if (line.startsWith("Pravidlo " + RULE + ":")) {
                inRule = true;
                lines.add(line);
            } else if (inRule) {
                if (line.startsWith("\t")) {
                    lines.add(line);
                } else {
                    break;
                }
            }
        }
        assertTrue("pravidlo " + RULE + " v logu chybí", !lines.isEmpty());
        return lines;
    }

    private List<String> problemLines(List<String> ruleLines) {
        List<String> problems = new ArrayList<>();
        for (String line : ruleLines) {
            if (line.startsWith("\tERROR:") || line.startsWith("\tWARNING:") || line.startsWith("\tINFO:")) {
                problems.add(line);
            }
        }
        return problems;
    }

    /**
     * Kopie syntetickeho balicku s hlavnim METS upravenym nahradou textu.
     */
    private File variant(String target, String replacement) throws Exception {
        File dir = new File(tmp.newFolder(), SAMPLE.getName());
        assertTrue(dir.mkdir());
        for (File file : SAMPLE.listFiles()) {
            String content = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            if (file.getName().startsWith("mets_")) {
                assertTrue("v METS chybí '" + target + "'", content.contains(target));
                content = content.replace(target, replacement);
            }
            Files.write(new File(dir, file.getName()).toPath(), content.getBytes(StandardCharsets.UTF_8));
        }
        return dir;
    }

    @Test
    public void dataDiscByDmfPassesRule() throws Exception {
        List<String> lines = ruleLines(SAMPLE);
        assertEquals("Pravidlo " + RULE + ": 0 problémů", lines.get(0));
        assertEquals(0, problemLines(lines).size());
    }

    @Test
    public void dataDiscWithoutIsoGroupFailsRule() throws Exception {
        List<String> lines = ruleLines(variant("<mets:fileGrp ID=\"ISOIMGGRP\" USE=\"isoimage\">", "<mets:fileGrp ID=\"PDFGRP\" USE=\"isoimage\">"));
        List<String> problems = problemLines(lines);
        assertEquals(lines.toString(), 2, problems.size());
        assertTrue(problems.get(0), problems.get(0).startsWith("\tERROR:") && problems.get(0).contains("nenalezen element mets:fileGrp s atributem ID=\"ISOIMGGRP\""));
        assertTrue(problems.get(1), problems.get(1).startsWith("\tERROR:") && problems.get(1).contains("neočekávaný element mets:fileGrp s atributem ID=\"PDFGRP\""));
    }

    /**
     * Hodnota USE monografii ("Images") u datoveho disku neodpovida DMF ("master"): chyba.
     */
    @Test
    public void dataDiscWithMonographUseFailsRule() throws Exception {
        List<String> lines = ruleLines(variant("<mets:fileGrp ID=\"MC_IMGGRP\" USE=\"master\">", "<mets:fileGrp ID=\"MC_IMGGRP\" USE=\"Images\">"));
        List<String> problems = problemLines(lines);
        assertEquals(lines.toString(), 1, problems.size());
        assertTrue(problems.get(0), problems.get(0).startsWith("\tERROR:")
                && problems.get(0).contains("ID=\"MC_IMGGRP\" obsahuje nepovolenou hodnotu atributu USE: 'Images' namísto očekávané 'master'"));
    }
}
