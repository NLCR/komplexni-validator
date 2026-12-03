package nkp.pspValidator.shared.externalUtils;

import nkp.pspValidator.shared.OperatingSystem;
import nkp.pspValidator.shared.externalUtils.ExternalUtilsTestSupport.CannedOutputExternalUtilManager;
import nkp.pspValidator.shared.externalUtils.validation.Validation;
import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static nkp.pspValidator.shared.externalUtils.ExternalUtilsTestSupport.*;
import static org.junit.Assert.*;

/**
 * Nástroj skončil běžným kódem, ale soubor nezpracoval (nenašel ho, nepřečetl, neumí jeho formát): validace má ohlásit
 * jednu chybu „nástroj … soubor nezkontroloval“, ne hlášky profilu „kontrolovaná hodnota nenalezena“ (issue #32).
 * <p>
 * Výstupy v src/test/resources/externalUtils/nezpracovano jsou skutečné výstupy nástrojů z macOS (3. 12. 2026,
 * JHOVE 1.34.0, Jpylyzer 2.2.1, MP3val 0.1.8, shntool 3.0.10, mpck 0.22, veraPDF 1.30, EPUBCheck 5.4.0), cesty
 * zkráceny na /data (u Jpylyzeru bez řádku „jp2In does not exist“ na stderr, který vypisoval kvůli nadbytečnému
 * argumentu v tehdejším příkazu). Očekávané hlášky jsou sestavené ručně z těchto souborů. Posuzuje se konfigurací každé platformy.
 */
public class NotProcessedFileTest {

    private static final String NO_EVIDENCE = "soubor nezkontroloval: ve výstupu chybí údaj o zpracování souboru";

    /** Výsledek procesu ze souborů nezpracovano/name.out a name.err. */
    private static CliCommand.Result result(String name, int exitCode) throws Exception {
        return new CliCommand.Result(exitCode, output("nezpracovano", name + ".out"), output("nezpracovano", name + ".err"));
    }

    private static List<String> problems(OperatingSystem os, ExternalUtil util, String execution, String fdmf, String copy, CliCommand.Result result) throws Exception {
        UtilHandler handler = new ExternalUtilManagerFactory(EXTERNAL_UTILS_CONFIG).buildExternalUtilManager(os)
                .getExecutionHandler(new ExternalUtilExecution(execution, util));
        assertNotNull(os + "/" + util + "/" + execution, handler);
        CannedOutputExternalUtilManager manager = new CannedOutputExternalUtilManager().withResult(util, handler, result);
        List<String> strings = new ArrayList<>();
        for (Validation.Problem problem : loadProfile(manager, fdmf, copy, util).validateProblems(execution, new File("x"))) {
            strings.add(problem.toString());
        }
        return strings;
    }

    /** Na každé platformě právě jedna chyba ERROR s daným textem. */
    private static void assertSingleError(String expected, ExternalUtil util, String execution, String fdmf, String copy, CliCommand.Result result) throws Exception {
        for (OperatingSystem os : OperatingSystem.values()) {
            assertEquals(os.name(), Collections.singletonList("ERROR: " + expected), problems(os, util, execution, fdmf, copy, result));
        }
    }

    /** Na každé platformě se vyhodnotí profil: aspoň minProblems hlášek a žádná o nezkontrolovaném souboru. */
    private static void assertProfileEvaluated(int minProblems, ExternalUtil util, String execution, String fdmf, String copy, CliCommand.Result result) throws Exception {
        for (OperatingSystem os : OperatingSystem.values()) {
            List<String> problems = problems(os, util, execution, fdmf, copy, result);
            assertTrue(os + ": " + problems, problems.size() >= minProblems);
            for (String problem : problems) {
                assertFalse(os + ": " + problem, problem.contains("nezkontroloval"));
            }
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // JHOVE: vždy kód 0, u nenalezeného nebo nečitelného souboru XML se stavem Unknown

    @Test
    public void jhoveFileNotFoundIsSingleError() throws Exception {
        // případ z issue #32 (na Windows azbuka v cestě): dřív 17 hlášek profilu na soubor
        assertSingleError("nástroj JHOVE " + NO_EVIDENCE + " (kód 0), výstup: 2026-12-03T15:58:11+01:00 Unknown File not found",
                ExternalUtil.JHOVE, "jp2k", "fund_unit_0.2", "mc", result("jhove_jp2k_nonexistent", 0));
        assertSingleError("nástroj JHOVE " + NO_EVIDENCE + " (kód 0), výstup: 2026-12-03T15:58:23+01:00 Unknown File not found",
                ExternalUtil.JHOVE, "wav", "audio_gram_0.5", "sa", result("jhove_wav_nonexistent", 0));
    }

    @Test
    public void jhoveUnreadableFileIsSingleError() throws Exception {
        assertSingleError("nástroj JHOVE " + NO_EVIDENCE + " (kód 0), výstup: 2026-12-03T15:58:10+01:00 Unknown File cannot be read",
                ExternalUtil.JHOVE, "jp2k", "fund_unit_0.2", "uc", result("jhove_jp2k_noread", 0));
    }

    @Test
    public void jhoveProcessedFilesAreEvaluatedByProfile() throws Exception {
        // platný JP2 („Well-Formed and valid“) i prázdný soubor („Not well-formed“): JHOVE soubor posoudil
        assertProfileEvaluated(0, ExternalUtil.JHOVE, "jp2k", "fund_unit_0.2", "mc", result("jhove_jp2k_valid", 0));
        assertProfileEvaluated(1, ExternalUtil.JHOVE, "jp2k", "fund_unit_0.2", "mc", result("jhove_jp2k_empty", 0));
        assertProfileEvaluated(0, ExternalUtil.JHOVE, "wav", "audio_gram_0.5", "sa", result("jhove_wav_valid", 0));
        assertProfileEvaluated(1, ExternalUtil.JHOVE, "wav", "audio_gram_0.5", "sa", result("jhove_wav_empty", 0));
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Jpylyzer: u nenalezeného souboru kód 249 (-7 na Windows), u nečitelného kód 0 a <success>False</success>

    @Test
    public void jpylyzerUnreadableFileIsSingleError() throws Exception {
        for (OperatingSystem os : OperatingSystem.values()) {
            List<String> problems = problems(os, ExternalUtil.JPYLYZER, "jp2k", "fund_unit_0.2", "mc", result("jpylyzer_noread", 0));
            assertEquals(os + ": " + problems, 1, problems.size());
            // stderr, pak texty z XML; celé se krátí na 300 znaků
            assertTrue(problems.get(0), problems.get(0).startsWith("ERROR: nástroj Jpylyzer " + NO_EVIDENCE + " (kód 0), "
                    + "výstup: User warning: unknown error, please report to developers "
                    + "by creating an issue at https://github.com/openpreserve/jpylyzer/issues jpylyzer 2.2.1 noread.jp2 /data/noread.jp2"));
            assertTrue(problems.get(0), problems.get(0).endsWith("…"));
        }
    }

    @Test
    public void jpylyzerProcessedFilesAreEvaluatedByProfile() throws Exception {
        // prázdný soubor Jpylyzer posoudí (<success>True</success>, isValid False): hlášky profilu zůstávají
        assertProfileEvaluated(0, ExternalUtil.JPYLYZER, "jp2k", "fund_unit_0.2", "mc", result("jpylyzer_valid", 0));
        assertProfileEvaluated(1, ExternalUtil.JPYLYZER, "jp2k", "fund_unit_0.2", "mc", result("jpylyzer_empty", 0));
    }

    // -----------------------------------------------------------------------------------------------------------------
    // MP3val: vždy kód 0

    @Test
    public void mp3valFileNotOpenedIsSingleError() throws Exception {
        assertSingleError("nástroj MP3val " + NO_EVIDENCE + " (kód 0), výstup: Cannot open input file \"neexistuje-xyz.mp3\" or it is empty",
                ExternalUtil.MP3VAL, "mp3", "audio_gram_0.5", "uca", result("mp3val_nonexistent", 0));
        assertSingleError("nástroj MP3val " + NO_EVIDENCE + " (kód 0), výstup: Cannot open input file \"07-noread.mp3\" or it is empty",
                ExternalUtil.MP3VAL, "mp3", "audio_gram_0.5", "uca", result("mp3val_noread", 0));
    }

    @Test
    public void mp3valProcessedFilesAreEvaluatedByProfile() throws Exception {
        // prázdný soubor MP3val projde až k „Done!“ (varování „Too few MPEG frames“): hlásí ho profil
        assertProfileEvaluated(0, ExternalUtil.MP3VAL, "mp3", "audio_gram_0.5", "uca", result("mp3val_valid", 0));
        assertProfileEvaluated(1, ExternalUtil.MP3VAL, "mp3", "audio_gram_0.5", "uca", result("mp3val_empty", 0));
    }

    // -----------------------------------------------------------------------------------------------------------------
    // shntool: kód 1 je běžný (i u souboru, který nezpracoval)

    @Test
    public void shntoolFileNotHandledIsSingleError() throws Exception {
        // dřív šest hlášek profilu na soubor
        assertSingleError("nástroj shntool " + NO_EVIDENCE + " (kód 1), výstup: shntool [info]: warning: cannot open non-existent file: [/data/neexistuje-xyz.wav]",
                ExternalUtil.SHNTOOL, "wav", "audio_gram_0.5", "sa", result("shntool_nonexistent", 1));
        assertSingleError("nástroj shntool " + NO_EVIDENCE + " (kód 1), výstup: shntool [info]: warning: none of the builtin format modules handle input file: [/data/03-empty.wav]",
                ExternalUtil.SHNTOOL, "wav", "audio_gram_0.5", "mca", result("shntool_empty", 1));
        assertSingleError("nástroj shntool " + NO_EVIDENCE + " (kód 1), výstup: shntool [info]: warning: encountered error [Permission denied] while opening file: [/data/07-noread.wav]",
                ExternalUtil.SHNTOOL, "wav", "audio_gram_0.5", "sa", result("shntool_noread", 1));
    }

    @Test
    public void shntoolProcessedFileIsEvaluatedByProfile() throws Exception {
        assertProfileEvaluated(0, ExternalUtil.SHNTOOL, "wav", "audio_gram_0.5", "sa", result("shntool_valid", 0));
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Checkmate (mpck): u prázdného souboru kód 0 bez řádku „result“

    @Test
    public void checkmateEmptyFileIsSingleError() throws Exception {
        // dřív pět hlášek profilu na soubor
        assertSingleError("nástroj Checkmate " + NO_EVIDENCE + " (kód 0), výstup: SUMMARY: /data/03-empty.mp3 empty file",
                ExternalUtil.CHECKMATE, "mp3", "audio_gram_0.5", "uca", result("checkmate_empty", 0));
    }

    @Test
    public void checkmateProcessedFileIsEvaluatedByProfile() throws Exception {
        assertProfileEvaluated(0, ExternalUtil.CHECKMATE, "mp3", "audio_gram_0.5", "uca", result("checkmate_valid", 0));
    }

    // -----------------------------------------------------------------------------------------------------------------
    // veraPDF: nečitelný soubor dá kód 0 a zprávu bez úlohy (totalJobs="0")

    @Test
    public void veraPdfUnreadableFileIsSingleError() throws Exception {
        for (OperatingSystem os : OperatingSystem.values()) {
            List<String> problems = problems(os, ExternalUtil.VERAPDF, "pdf", "emonograph_3.1", "pdf", result("verapdf_noread", 0));
            assertEquals(os + ": " + problems, 1, problems.size());
            assertTrue(problems.get(0), problems.get(0).startsWith("ERROR: nástroj veraPDF " + NO_EVIDENCE + " (kód 0), výstup: "));
            assertTrue(problems.get(0), problems.get(0).contains("SEVERE: Couldn't process: /data/07-noread.pdf is not a readable file."));
            // z XML jen texty elementů
            assertFalse(problems.get(0), problems.get(0).contains("<"));
            assertFalse(problems.get(0), problems.get(0).contains("buildInformation"));
        }
    }

    @Test
    public void veraPdfUnparsableFileIsSingleError() throws Exception {
        // prázdný soubor (kód 7, úloha s taskException místo validationReport): dřív dvě hlášky profilu
        // „kontrolovaná hodnota nenalezena“, příčina se neukázala
        for (OperatingSystem os : OperatingSystem.values()) {
            List<String> problems = problems(os, ExternalUtil.VERAPDF, "pdf", "emonograph_3.1", "pdf", result("verapdf_empty", 7));
            assertEquals(os + ": " + problems, 1, problems.size());
            assertTrue(problems.get(0), problems.get(0).startsWith("ERROR: nástroj veraPDF " + NO_EVIDENCE + " (kód 7), výstup: "));
            assertTrue(problems.get(0), problems.get(0).contains("WARNING: /data/03-empty.pdf doesn't appear to be a valid PDF."));
        }
    }

    @Test
    public void veraPdfProcessedFileIsEvaluatedByProfile() throws Exception {
        // PDF, které veraPDF posoudilo (nevyhovuje PDF/A, kód 1): hlásí ho profil
        assertProfileEvaluated(1, ExternalUtil.VERAPDF, "pdf", "emonograph_3.1", "pdf", result("verapdf_valid", 1));
    }

    // -----------------------------------------------------------------------------------------------------------------
    // EPUBCheck: nenalezený soubor dá kód 1 a XML se stavem Well-formed bez zpráv

    @Test
    public void epubcheckFileNotFoundIsSingleError() throws Exception {
        assertSingleError("nástroj EPUBCheck " + NO_EVIDENCE + " (kód 1), výstup: File not found: \"/data/neexistuje-xyz.epub\" "
                        + "2026-12-03T15:58:58+01:00 application/octet-stream Well-formed FileName neexistuje-xyz.epub Info",
                ExternalUtil.EPUBCHECK, "epub", "emonograph_3.1", "epub", result("epubcheck_nonexistent", 1));
    }

    @Test
    public void epubcheckProcessedFilesAreEvaluatedByProfile() throws Exception {
        // prázdný i nečitelný soubor: EPUBCheck vypíše vlastní zprávu (PKG-008), hlásí ji profil jako ve Validátoru e-publikací
        assertProfileEvaluated(0, ExternalUtil.EPUBCHECK, "epub", "emonograph_3.1", "epub", result("epubcheck_valid", 1));
        assertProfileEvaluated(1, ExternalUtil.EPUBCHECK, "epub", "emonograph_3.1", "epub", result("epubcheck_empty", 1));
        assertProfileEvaluated(1, ExternalUtil.EPUBCHECK, "epub", "emonograph_3.1", "epub", result("epubcheck_noread", 1));
    }
}
