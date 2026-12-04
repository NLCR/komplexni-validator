package nkp.pspValidator.shared.engine.validationFunctions;

import nkp.pspValidator.shared.engine.Engine;
import nkp.pspValidator.shared.engine.Level;
import nkp.pspValidator.shared.engine.ValueEvaluation;
import nkp.pspValidator.shared.engine.ValueType;
import nkp.pspValidator.shared.engine.exceptions.ContractException;
import nkp.pspValidator.shared.engine.params.ValueParam;
import nkp.pspValidator.shared.engine.types.Identifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Created by Martin Řehánek on 27.10.16.
 */
public class VfCheckIdentifiersNoDuplicates extends ValidationFunction {

    public static final String PARAM_IDENTIFIER_LIST = "identifier_list";
    public static final String PARAM_IDENTIFIER_LIST_LIST = "identifier_list_list";
    public static final String PARAM_IGNORED_TYPE_LIST = "ignored_type_list";
    // volitelna uroven hlasky, vychozi ERROR (issue #224); zadne fDMF ji dnes nenastavuje (e-publikace mely do 3.0-beta
    // WARNING jako Validator e-publikaci, zruseno v issue #275)
    public static final String PARAM_LEVEL = "level";

    public VfCheckIdentifiersNoDuplicates(String name, Engine engine) {
        super(name, engine, new Contract()
                .withValueParam(PARAM_IDENTIFIER_LIST, ValueType.IDENTIFIER_LIST, 0, null)
                .withValueParam(PARAM_IDENTIFIER_LIST_LIST, ValueType.IDENTIFIER_LIST_LIST, 0, null)
                .withValueParam(PARAM_IGNORED_TYPE_LIST, ValueType.STRING_LIST, 0, 1)
                .withValueParam(PARAM_LEVEL, ValueType.LEVEL, 0, 1)
        );
    }

    @Override
    public ValidationResult validate() {
        try {
            checkContractCompliance();

            List<List<Identifier>> idListList = new ArrayList<>();
            //just list of id  - but possibly multiple param  occurence
            List<ValueParam> idListParams = valueParams.getParams(PARAM_IDENTIFIER_LIST);
            for (ValueParam param : idListParams) {
                ValueEvaluation eval = param.getEvaluation();
                List<Identifier> list = (List<Identifier>) eval.getData();
                if (list == null) {
                    return invalidValueParamNull(PARAM_IDENTIFIER_LIST, eval);
                } else {
                    idListList.add(list);
                }
            }
            //list of lists of id
            List<ValueParam> idListListParams = valueParams.getParams(PARAM_IDENTIFIER_LIST_LIST);
            for (ValueParam param : idListListParams) {
                ValueEvaluation eval = param.getEvaluation();
                List<List<Identifier>> listList = (List<List<Identifier>>) eval.getData();
                if (listList == null) {
                    return invalidValueParamNull(PARAM_IDENTIFIER_LIST_LIST, eval);
                } else {
                    idListList.addAll(listList);
                }
            }

            //ignored types
            List<String> ignoredTypes = new ArrayList<>();
            List<ValueParam> ignoredTypesParam = valueParams.getParams(PARAM_IGNORED_TYPE_LIST);
            if (!ignoredTypesParam.isEmpty()) {
                ValueEvaluation eval = ignoredTypesParam.get(0).getEvaluation();
                ignoredTypes = (List<String>) eval.getData();
                if (ignoredTypes == null) {
                    return invalidValueParamNull(PARAM_IGNORED_TYPE_LIST, eval);
                }
            }

            Level level = Level.ERROR;
            List<ValueParam> levelParam = valueParams.getParams(PARAM_LEVEL);
            if (!levelParam.isEmpty()) {
                ValueEvaluation eval = levelParam.get(0).getEvaluation();
                if (eval.getData() == null) {
                    return invalidValueParamNull(PARAM_LEVEL, eval);
                }
                level = (Level) eval.getData();
            }

            return validate(idListList, ignoredTypes, level);
        } catch (ContractException e) {
            return invalidContractNotMet(e);
        } catch (Throwable e) {
            return invalidUnexpectedError(e);
        }
    }

    ValidationResult validate(List<List<Identifier>> idListList, List<String> ignoredTypes) {
        return validate(idListList, ignoredTypes, Level.ERROR);
    }

    ValidationResult validate(List<List<Identifier>> idListList, List<String> ignoredTypes, Level level) {
        ValidationResult result = new ValidationResult();
        for (List<Identifier> idList : idListList) {
            // duplicita = stejny typ i hodnota; porovnava se se vsemi drivejsimi identifikatory tehoz typu, ne jen s prvnim
            // (puvodni mapa typ -> prvni hodnota neodhalila napr. uuid A, B, B)
            Set<Identifier> seen = new HashSet<>();
            for (Identifier id : idList) {
                if (!ignoredTypes.contains(id.getType())) {
                    if (!seen.add(id)) {
                        result.addError(new ValidationProblem(level, String.format("seznam obsahuje duplikovaný identifikátor '%s'", id.toString()))
                                .withSimpleMessage("seznam obsahuje duplikovaný identifikátor")
                                .withLabel("id_type=" + id.getType())
                                .withReferencedValue(id.toString())
                        );
                    }
                }
            }
        }
        return result;
    }
}
