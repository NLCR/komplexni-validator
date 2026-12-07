package nkp.pspValidator.shared.engine;

import nkp.pspValidator.shared.XmlUtils;
import nkp.pspValidator.shared.engine.validationFunctions.ValidationProblem;
import nkp.pspValidator.shared.engine.validationFunctions.ValidationResult;
import nkp.pspValidator.shared.metadataProfile.DictionaryManager;
import nkp.pspValidator.shared.metadataProfile.MetadataProfile;
import nkp.pspValidator.shared.metadataProfile.MetadataProfileParser;
import nkp.pspValidator.shared.metadataProfile.MetadataProfileValidator;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import java.io.File;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/**
 * KV #271: profily MIX archivni kopie (techProfiles/mix_mc.xml) a element TargetData (NDD 9.3).
 * <p>
 * Podle schematu MIX 2.0 (fDMF/.../xsd/mix_2.0.xsd, typ ImageAssessmentMetadataType) je TargetData primym potomkem
 * ImageAssessmentMetadata, sourozencem SpatialMetrics a ImageColorEncoding; v DMF (napr. Monografie 2.3, kap. 7.5.4)
 * stoji {@code x<TargetData>} na stejne urovni jako {@code x<ImageColorEncoding>}. Hodnoty targetType povoluje
 * schema jen {@code external} a {@code internal} (targetTypeType). Text DMF uvadi „0= external, 1= internal“, hodnoty
 * 0 a 1 ale schema odmita; NK (J. Bilwachs v #271, 7. 12. 2026) potvrdila hodnoty podle XSD.
 * <p>
 * Zaznam se validuje primo proti profilu (jako pravidla MIX_FOR_FIRST_MASTER_COPY_MATCHES_PROFILE
 * a MIX_FOR_OTHER_MASTER_COPIES_MATCHES_PROFILE, ktera profilu predavaji element mets:techMD).
 */
public class MixTargetDataProfileTest {

    private static final String MIX_NS = "http://www.loc.gov/mix/v20";
    private static final String PARENT_PATH = "/mets:techMD/mets:mdWrap/mets:xmlData/mix:mix/mix:ImageAssessmentMetadata";

    /** misto pro vlozeni TargetData primo pod ImageAssessmentMetadata (za ImageColorEncoding) */
    private static final String AT_ASSESSMENT = "<!--TD_ASSESSMENT-->";
    /** misto pro vlozeni TargetData pod ImageColorEncoding (puvodni chybne umisteni v profilech) */
    private static final String AT_COLOR = "<!--TD_COLOR-->";

    /** MIX archivni kopie podle zaznamu MIX_002 testovaciho balicku fund_unit_0.2/valid_clipping */
    private static final String MIX = ""
            + "<mix:mix xmlns:mix=\"" + MIX_NS + "\">\n"
            + "  <mix:BasicDigitalObjectInformation>\n"
            + "    <mix:ObjectIdentifier>\n"
            + "      <mix:objectIdentifierType>JHOVE</mix:objectIdentifierType>\n"
            + "      <mix:objectIdentifierValue>MC_nk-00027x_0001</mix:objectIdentifierValue>\n"
            + "    </mix:ObjectIdentifier>\n"
            + "    <mix:FormatDesignation>\n"
            + "      <mix:formatName>image/jp2</mix:formatName>\n"
            + "      <mix:formatVersion>1.0</mix:formatVersion>\n"
            + "    </mix:FormatDesignation>\n"
            + "    <mix:byteOrder>big endian</mix:byteOrder>\n"
            + "    <mix:Compression>\n"
            + "      <mix:compressionScheme>JPEG 2000 Lossless</mix:compressionScheme>\n"
            + "    </mix:Compression>\n"
            + "  </mix:BasicDigitalObjectInformation>\n"
            + "  <mix:BasicImageInformation>\n"
            + "    <mix:BasicImageCharacteristics>\n"
            + "      <mix:imageWidth>1685</mix:imageWidth>\n"
            + "      <mix:imageHeight>2806</mix:imageHeight>\n"
            + "      <mix:PhotometricInterpretation>\n"
            + "        <mix:colorSpace>RGB</mix:colorSpace>\n"
            + "      </mix:PhotometricInterpretation>\n"
            + "    </mix:BasicImageCharacteristics>\n"
            + "    <mix:SpecialFormatCharacteristics>\n"
            + "      <mix:JPEG2000>\n"
            + "        <mix:CodecCompliance>\n"
            + "          <mix:codec>Kakadu</mix:codec>\n"
            + "          <mix:codecVersion>8.0</mix:codecVersion>\n"
            + "          <mix:codestreamProfile>P1</mix:codestreamProfile>\n"
            + "          <mix:complianceClass>C1</mix:complianceClass>\n"
            + "        </mix:CodecCompliance>\n"
            + "        <mix:EncodingOptions>\n"
            + "          <mix:Tiles>\n"
            + "            <mix:tileWidth>4096</mix:tileWidth>\n"
            + "            <mix:tileHeight>4096</mix:tileHeight>\n"
            + "          </mix:Tiles>\n"
            + "          <mix:qualityLayers>1</mix:qualityLayers>\n"
            + "          <mix:resolutionLevels>5</mix:resolutionLevels>\n"
            + "        </mix:EncodingOptions>\n"
            + "      </mix:JPEG2000>\n"
            + "    </mix:SpecialFormatCharacteristics>\n"
            + "  </mix:BasicImageInformation>\n"
            + "  <mix:ImageAssessmentMetadata>\n"
            + "    <mix:SpatialMetrics>\n"
            + "      <mix:samplingFrequencyUnit>in.</mix:samplingFrequencyUnit>\n"
            + "      <mix:xSamplingFrequency><mix:numerator>300</mix:numerator><mix:denominator>1</mix:denominator></mix:xSamplingFrequency>\n"
            + "      <mix:ySamplingFrequency><mix:numerator>300</mix:numerator><mix:denominator>1</mix:denominator></mix:ySamplingFrequency>\n"
            + "    </mix:SpatialMetrics>\n"
            + "    <mix:ImageColorEncoding>\n"
            + "      <mix:BitsPerSample>\n"
            + "        <mix:bitsPerSampleValue>8</mix:bitsPerSampleValue>\n"
            + "        <mix:bitsPerSampleValue>8</mix:bitsPerSampleValue>\n"
            + "        <mix:bitsPerSampleValue>8</mix:bitsPerSampleValue>\n"
            + "        <mix:bitsPerSampleUnit>integer</mix:bitsPerSampleUnit>\n"
            + "      </mix:BitsPerSample>\n"
            + "      <mix:samplesPerPixel>3</mix:samplesPerPixel>\n"
            + "      " + AT_COLOR + "\n"
            + "    </mix:ImageColorEncoding>\n"
            + "    " + AT_ASSESSMENT + "\n"
            + "  </mix:ImageAssessmentMetadata>\n"
            + "  <mix:ChangeHistory>\n"
            + "    <mix:ImageProcessing>\n"
            + "      <mix:dateTimeProcessed>2026-09-01T10:00:00</mix:dateTimeProcessed>\n"
            + "      <mix:sourceData>0001.tif</mix:sourceData>\n"
            + "    </mix:ImageProcessing>\n"
            + "  </mix:ChangeHistory>\n"
            + "</mix:mix>\n";

    /** uplny TargetData: vsechny prvky, ktere DMF oznacuje jako M, i doporucene (MA, R) */
    private static String targetData(String targetType) {
        return "<mix:TargetData>\n"
                + "  <mix:targetType>" + targetType + "</mix:targetType>\n"
                + "  <mix:TargetID>\n"
                + "    <mix:targetManufacturer>Kodak</mix:targetManufacturer>\n"
                + "    <mix:targetName>Q-13</mix:targetName>\n"
                + "    <mix:targetNo>1</mix:targetNo>\n"
                + "    <mix:targetMedia>paper</mix:targetMedia>\n"
                + "  </mix:TargetID>\n"
                + "  <mix:externalTarget>http://www.example.org/target.tif</mix:externalTarget>\n"
                + "  <mix:performanceData>http://www.example.org/performance.xml</mix:performanceData>\n"
                + "</mix:TargetData>\n";
    }

    private static String mix(String atAssessment, String atColor) {
        return MIX.replace(AT_ASSESSMENT, atAssessment).replace(AT_COLOR, atColor);
    }

    private static String techMd(String mix) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<mets:techMD xmlns:mets=\"http://www.loc.gov/METS/\" ID=\"MIX_002\">\n"
                + "<mets:mdWrap MDTYPE=\"NISOIMG\" MIMETYPE=\"text/xml\"><mets:xmlData>\n"
                + mix
                + "</mets:xmlData></mets:mdWrap>\n"
                + "</mets:techMD>\n";
    }

    /** fDMF s profilem mix_mc.xml */
    private static List<String> allFdmf;
    /** fDMF, jejichz pravidla profil mix_mc pouzivaji */
    private static List<String> usedFdmf;
    private static Schema mixSchema;

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @BeforeClass
    public static void init() throws Exception {
        allFdmf = new ArrayList<>();
        usedFdmf = new ArrayList<>();
        File[] dirs = new File(FdmfTestSupport.VALIDATOR_CONFIG_DIR, "fDMF").listFiles(File::isDirectory);
        assertNotNull(dirs);
        Arrays.sort(dirs);
        for (File dir : dirs) {
            if (new File(dir, "techProfiles/mix_mc.xml").isFile()) {
                allFdmf.add(dir.getName());
                String rules = new String(Files.readAllBytes(new File(dir, "rules.xml").toPath()), StandardCharsets.UTF_8);
                if (rules.contains(">mix_mc<")) {
                    usedFdmf.add(dir.getName());
                }
            }
        }
        // rozsah z analyzy #271: 39 profilu, 31 z nich pouzivanych (e-publikace profil maji, ale nepouzivaji)
        assertEquals(allFdmf.toString(), 39, allFdmf.size());
        assertEquals(usedFdmf.toString(), 31, usedFdmf.size());
        File xsd = new File(FdmfTestSupport.VALIDATOR_CONFIG_DIR, "fDMF/monograph_2.3/xsd/mix_2.0.xsd");
        mixSchema = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema(xsd);
    }

    private List<ValidationProblem> validate(String fdmf, String mix) throws Exception {
        File configDir = FdmfTestSupport.VALIDATOR_CONFIG_DIR;
        File profileFile = new File(configDir, "fDMF/" + fdmf + "/techProfiles/mix_mc.xml");
        MetadataProfileParser parser = new MetadataProfileParser(new DictionaryManager(new File(configDir, "dictionaries")));
        MetadataProfile profile = parser.parseProfile(profileFile);
        File file = tmp.newFile();
        Files.write(file.toPath(), techMd(mix).getBytes(StandardCharsets.UTF_8));
        Document doc = XmlUtils.buildDocumentFromFile(file, true);
        ValidationResult result = new ValidationResult();
        MetadataProfileValidator.validate(profile, file, doc, result, "MIX_002");
        return result.getProblems();
    }

    /** @return hlasky urovne WARNING a ERROR */
    private List<String> problems(String fdmf, String mix) throws Exception {
        List<String> found = new ArrayList<>();
        for (ValidationProblem problem : validate(fdmf, mix)) {
            if (problem.getLevel() != Level.INFO) {
                found.add(problem.getLevel() + ": " + problem.getFullMessage());
            }
        }
        return found;
    }

    /** @return hlasky urovne INFO, ktere zminuji TargetData nebo jeho potomky */
    private List<String> targetDataInfos(String fdmf, String mix) throws Exception {
        List<String> found = new ArrayList<>();
        for (ValidationProblem problem : validate(fdmf, mix)) {
            String message = problem.getFullMessage();
            if (problem.getLevel() == Level.INFO && message.contains("TargetData")) {
                found.add(message);
            }
        }
        return found;
    }

    private static boolean validBySchema(String mix) throws Exception {
        try {
            mixSchema.newValidator().validate(new StreamSource(new StringReader(mix)));
            return true;
        } catch (SAXException e) {
            return false;
        }
    }

    @Test
    public void samplesAgainstMixSchema() throws Exception {
        // ocekavani testu vychazi ze schematu: overeni, ze vzorky schema opravdu prijima nebo odmita
        assertTrue(validBySchema(mix("", "")));
        assertTrue(validBySchema(mix(targetData("external"), "")));
        assertTrue(validBySchema(mix(targetData("internal"), "")));
        assertFalse(validBySchema(mix(targetData("0"), "")));
        assertFalse(validBySchema(mix(targetData("1"), "")));
        assertFalse(validBySchema(mix("", targetData("internal"))));
    }

    @Test
    public void withoutTargetDataNoProblemsAndRecommendedInfoOnAssessmentMetadata() throws Exception {
        for (String fdmf : allFdmf) {
            String mix = mix("", "");
            assertEquals(fdmf, new ArrayList<String>(), problems(fdmf, mix));
            // TargetData je v DMF MA (povinne, je-li aplikovatelne), profil ho vede jako nepovinny: chybi = jedno INFO
            List<String> infos = targetDataInfos(fdmf, mix);
            assertEquals(fdmf + ": " + infos, 1, infos.size());
            assertTrue(fdmf + ": " + infos.get(0), infos.get(0).contains(PARENT_PATH + ": nenalezen očekávaný doporučený element 'mix:TargetData'"));
        }
    }

    @Test
    public void targetDataUnderAssessmentMetadataWithExternalOrInternalPasses() throws Exception {
        for (String fdmf : allFdmf) {
            for (String targetType : new String[]{"external", "internal"}) {
                String mix = mix(targetData(targetType), "");
                assertEquals(fdmf + " " + targetType, new ArrayList<String>(), problems(fdmf, mix));
                // uplny TargetData: zadne INFO o chybejicim TargetData ani jeho doporucenych potomcich
                assertEquals(fdmf + " " + targetType, new ArrayList<String>(), targetDataInfos(fdmf, mix));
            }
        }
    }

    @Test
    public void targetTypeZeroOrOneFails() throws Exception {
        for (String fdmf : allFdmf) {
            for (String targetType : new String[]{"0", "1"}) {
                List<String> problems = problems(fdmf, mix(targetData(targetType), ""));
                assertEquals(fdmf + " " + targetType + ": " + problems, 1, problems.size());
                String problem = problems.get(0);
                assertTrue(problem, problem.startsWith("ERROR: "));
                assertTrue(problem, problem.contains(PARENT_PATH + "/mix:TargetData/mix:targetType"));
                assertTrue(problem, problem.contains("'" + targetType + "'"));
            }
        }
    }

    @Test
    public void targetTypeOtherCaseFails() throws Exception {
        // schema rozlisuje velikost pismen (enumeration), hodnota "Internal" neni platna
        assertFalse(validBySchema(mix(targetData("Internal"), "")));
        List<String> problems = problems("monograph_2.3", mix(targetData("Internal"), ""));
        assertEquals(problems.toString(), 1, problems.size());
        assertTrue(problems.get(0), problems.get(0).startsWith("ERROR: ") && problems.get(0).contains("mix:targetType"));
    }

    @Test
    public void missingTargetTypeInTargetDataFails() throws Exception {
        // targetType je v DMF povinny (M) ve vsech verzich, profil ho kontroluje jen na spravnem miste
        String withoutType = targetData("internal").replace("  <mix:targetType>internal</mix:targetType>\n", "");
        assertFalse(withoutType.contains("targetType"));
        for (String fdmf : allFdmf) {
            List<String> problems = problems(fdmf, mix(withoutType, ""));
            assertEquals(fdmf + ": " + problems, 1, problems.size());
            assertTrue(problems.get(0), problems.get(0).startsWith("ERROR: ")
                    && problems.get(0).contains(PARENT_PATH + "/mix:TargetData")
                    && problems.get(0).contains("'mix:targetType'"));
        }
    }

    @Test
    public void targetDataUnderImageColorEncodingIsUnexpected() throws Exception {
        // chybne umisteni podle schematu: profil ho hlasi jako neocekavany element a obsah nekontroluje
        for (String fdmf : allFdmf) {
            List<String> problems = problems(fdmf, mix("", targetData("internal")));
            assertEquals(fdmf + ": " + problems, 1, problems.size());
            assertTrue(problems.get(0), problems.get(0).startsWith("WARNING: ")
                    && problems.get(0).contains(PARENT_PATH + "/mix:ImageColorEncoding")
                    && problems.get(0).contains("neočekávaný element 'mix:TargetData'"));
        }
    }
}
