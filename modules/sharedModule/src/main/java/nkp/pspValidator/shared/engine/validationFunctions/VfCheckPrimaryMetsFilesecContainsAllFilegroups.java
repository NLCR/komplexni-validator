package nkp.pspValidator.shared.engine.validationFunctions;


import nkp.pspValidator.shared.engine.Engine;
import nkp.pspValidator.shared.engine.Level;
import nkp.pspValidator.shared.engine.ValueEvaluation;
import nkp.pspValidator.shared.engine.ValueType;
import nkp.pspValidator.shared.engine.exceptions.ContractException;
import nkp.pspValidator.shared.engine.exceptions.InvalidXPathExpressionException;
import nkp.pspValidator.shared.engine.exceptions.XmlFileParsingException;
import nkp.pspValidator.shared.engine.params.ValueParam;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpression;
import javax.xml.xpath.XPathExpressionException;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Kontroluje, ze mets:fileSec hlavniho METS obsahuje prave vyjmenovane skupiny mets:fileGrp (atributy ID a USE).
 * Vycet skupin funkce nezna, predava ho fDMF (issue #277): skupiny se mezi typy dokumentu lisi poctem (datove disky maji
 * navic ISOIMGGRP, zvuk tri zvukove skupiny) i hodnotami USE (monografie "Images", datove disky a zvuk "master").
 * <p>
 * Created by Martin Řehánek on 1.11.16.
 */
public class VfCheckPrimaryMetsFilesecContainsAllFilegroups extends ValidationFunction {

    public static final String PARAM_PRIMARY_METS_FILE = "primary-mets_file";
    // povinne skupiny: ID a k nemu hodnota USE na stejne pozici druheho seznamu
    public static final String PARAM_FILEGROUP_IDS = "filegroup_ids";
    public static final String PARAM_FILEGROUP_USES = "filegroup_uses";
    // nepovinne skupiny (napr. MC_AUDIOGRP u zvuku): chybet smi, ale kdyz jsou, kontroluje se USE
    public static final String PARAM_OPTIONAL_FILEGROUP_IDS = "optional_filegroup_ids";
    public static final String PARAM_OPTIONAL_FILEGROUP_USES = "optional_filegroup_uses";
    // volitelna uroven hlasky o jine hodnote USE, vychozi ERROR; chybejici a nadbytecna skupina je vzdy ERROR
    public static final String PARAM_USE_LEVEL = "use_level";

    public VfCheckPrimaryMetsFilesecContainsAllFilegroups(String name, Engine engine) {
        super(name, engine, new Contract()
                .withValueParam(PARAM_PRIMARY_METS_FILE, ValueType.FILE, 1, 1)
                .withValueParam(PARAM_FILEGROUP_IDS, ValueType.STRING_LIST, 1, 1)
                .withValueParam(PARAM_FILEGROUP_USES, ValueType.STRING_LIST, 1, 1)
                .withValueParam(PARAM_OPTIONAL_FILEGROUP_IDS, ValueType.STRING_LIST, 0, 1)
                .withValueParam(PARAM_OPTIONAL_FILEGROUP_USES, ValueType.STRING_LIST, 0, 1)
                .withValueParam(PARAM_USE_LEVEL, ValueType.LEVEL, 0, 1)
        );
    }

    @Override
    public ValidationResult validate() {
        try {
            checkContractCompliance();

            ValueEvaluation paramEvaluation = valueParams.getParams(PARAM_PRIMARY_METS_FILE).get(0).getEvaluation();
            File file = (File) paramEvaluation.getData();
            if (file == null) {
                return invalidValueParamNull(PARAM_PRIMARY_METS_FILE, paramEvaluation);
            } else if (file.isDirectory()) {
                return singlErrorResult(invalidFileIsDir(file));
            } else if (!file.canRead()) {
                return singlErrorResult(invalidCannotReadDir(file));
            }

            ValueEvaluation idsEvaluation = valueParams.getParams(PARAM_FILEGROUP_IDS).get(0).getEvaluation();
            List<String> ids = (List<String>) idsEvaluation.getData();
            if (ids == null) {
                return invalidValueParamNull(PARAM_FILEGROUP_IDS, idsEvaluation);
            }
            ValueEvaluation usesEvaluation = valueParams.getParams(PARAM_FILEGROUP_USES).get(0).getEvaluation();
            List<String> uses = (List<String>) usesEvaluation.getData();
            if (uses == null) {
                return invalidValueParamNull(PARAM_FILEGROUP_USES, usesEvaluation);
            }

            List<String> optionalIds = Collections.emptyList();
            List<ValueParam> optionalIdsParams = valueParams.getParams(PARAM_OPTIONAL_FILEGROUP_IDS);
            if (!optionalIdsParams.isEmpty()) {
                ValueEvaluation evaluation = optionalIdsParams.get(0).getEvaluation();
                optionalIds = (List<String>) evaluation.getData();
                if (optionalIds == null) {
                    return invalidValueParamNull(PARAM_OPTIONAL_FILEGROUP_IDS, evaluation);
                }
            }
            List<String> optionalUses = Collections.emptyList();
            List<ValueParam> optionalUsesParams = valueParams.getParams(PARAM_OPTIONAL_FILEGROUP_USES);
            if (!optionalUsesParams.isEmpty()) {
                ValueEvaluation evaluation = optionalUsesParams.get(0).getEvaluation();
                optionalUses = (List<String>) evaluation.getData();
                if (optionalUses == null) {
                    return invalidValueParamNull(PARAM_OPTIONAL_FILEGROUP_USES, evaluation);
                }
            }

            Level useLevel = Level.ERROR;
            List<ValueParam> useLevelParams = valueParams.getParams(PARAM_USE_LEVEL);
            if (!useLevelParams.isEmpty()) {
                ValueEvaluation evaluation = useLevelParams.get(0).getEvaluation();
                useLevel = (Level) evaluation.getData();
                if (useLevel == null) {
                    return invalidValueParamNull(PARAM_USE_LEVEL, evaluation);
                }
            }

            return validate(file, ids, uses, optionalIds, optionalUses, useLevel);
        } catch (ContractException e) {
            return invalidContractNotMet(e);
        } catch (Throwable e) {
            return invalidUnexpectedError(e);
        }
    }

    ValidationResult validate(File file, List<String> ids, List<String> uses,
                              List<String> optionalIds, List<String> optionalUses, Level useLevel) {
        ValidationResult result = new ValidationResult();
        // chyby konfigurace fDMF: bez spolehliveho vyctu nema smysl soubor kontrolovat
        if (ids.size() != uses.size()) {
            result.addError(invalid(Level.ERROR, "parametry '%s' (%d položek) a '%s' (%d položek) musí mít stejný počet položek",
                    PARAM_FILEGROUP_IDS, ids.size(), PARAM_FILEGROUP_USES, uses.size()));
            return result;
        }
        if (optionalIds.size() != optionalUses.size()) {
            result.addError(invalid(Level.ERROR, "parametry '%s' (%d položek) a '%s' (%d položek) musí mít stejný počet položek",
                    PARAM_OPTIONAL_FILEGROUP_IDS, optionalIds.size(), PARAM_OPTIONAL_FILEGROUP_USES, optionalUses.size()));
            return result;
        }
        Set<String> knownIds = new HashSet<>();
        List<String> allIds = new ArrayList<>(ids);
        allIds.addAll(optionalIds);
        for (String id : allIds) {
            if (!knownIds.add(id)) {
                result.addError(invalid(Level.ERROR, "skupina s ID=\"%s\" je ve výčtu skupin mets:fileGrp uvedena vícekrát", id));
                return result;
            }
        }

        try {
            Document doc = engine.getXmlDocument(file, true);
            for (int i = 0; i < ids.size(); i++) {
                checkFileGroupOk(file, doc, ids.get(i), uses.get(i), true, useLevel, result);
            }
            for (int i = 0; i < optionalIds.size(); i++) {
                checkFileGroupOk(file, doc, optionalIds.get(i), optionalUses.get(i), false, useLevel, result);
            }
            checkNoOtherFilegroups(file, doc, knownIds, result);
        } catch (XmlFileParsingException e) {
            result.addError(invalid(e));
        } catch (InvalidXPathExpressionException e) {
            result.addError(invalid(e));
        } catch (XPathExpressionException e) {
            result.addError(invalid(e));
        }
        return result;
    }

    private void checkNoOtherFilegroups(File file, Document doc, Set<String> knownIds, ValidationResult result) throws InvalidXPathExpressionException, XPathExpressionException {
        XPathExpression xpath = engine.buildXpath("/mets:mets/mets:fileSec/mets:fileGrp");
        NodeList fileGrpEls = (NodeList) xpath.evaluate(doc, XPathConstants.NODESET);
        for (int i = 0; i < fileGrpEls.getLength(); i++) {
            Element fileGrpEl = (Element) fileGrpEls.item(i);
            if (!fileGrpEl.hasAttribute("ID")) {
                result.addError(invalid(Level.ERROR, file, "neočekávaný element mets:fileGrp bez atributu ID"));
            } else if (!knownIds.contains(fileGrpEl.getAttribute("ID"))) {
                result.addError(invalid(Level.ERROR, file, "neočekávaný element mets:fileGrp s atributem ID=\"%s\"", fileGrpEl.getAttribute("ID")));
            }
        }
    }

    private void checkFileGroupOk(File file, Document doc, String id, String useExpected, boolean mandatory, Level useLevel, ValidationResult result) throws InvalidXPathExpressionException, XPathExpressionException {
        XPathExpression xpath = engine.buildXpath("/mets:mets/mets:fileSec/mets:fileGrp[@ID='" + id + "']");
        NodeList fileGrpEls = (NodeList) xpath.evaluate(doc, XPathConstants.NODESET);
        if (fileGrpEls.getLength() == 0) {
            if (mandatory) {
                result.addError(invalid(Level.ERROR, file, "nenalezen element mets:fileGrp s atributem ID=\"%s\"", id));
            }
            return;
        }
        if (fileGrpEls.getLength() > 1) {
            result.addError(invalid(Level.ERROR, file, "element mets:fileGrp s atributem ID=\"%s\" se vyskytuje vícekrát (%d)", id, fileGrpEls.getLength()));
        }
        for (int i = 0; i < fileGrpEls.getLength(); i++) {
            String useFound = ((Element) fileGrpEls.item(i)).getAttribute("USE");
            if (!useExpected.equals(useFound)) {
                result.addError(invalid(useLevel, file,
                        "element mets:fileGrp s atributem ID=\"%s\" obsahuje nepovolenou hodnotu atributu USE: '%s' namísto očekávané '%s'",
                        id, useFound, useExpected));
            }
        }
    }

}
