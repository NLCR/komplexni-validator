package nkp.pspValidator.shared;

import nkp.pspValidator.shared.engine.Level;
import nkp.pspValidator.shared.engine.Rule;
import nkp.pspValidator.shared.engine.RulesSection;
import nkp.pspValidator.shared.engine.validationFunctions.ValidationFunction;
import nkp.pspValidator.shared.engine.validationFunctions.ValidationProblem;
import nkp.pspValidator.shared.engine.validationFunctions.ValidationResult;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Protokol balíku, u kterého nejde určit typ dokumentu a verzi DMF, a proto ani fDMF, podle které by se validoval
 * (issue #186): chybí nebo je zdvojený soubor PRIMARY-METS či INFO, soubor není well-formed, METS má neznámý typ,
 * pro zjištěnou verzi není fDMF, nebo adresář vůbec není balík.
 * <p>
 * Protokol (textový i XML) má jednu umělou sekci s jedním pravidlem a jedinou chybou (ERROR) s důvodem, verdikt je
 * nevalidní. V XML je {@code fdmf/@type} {@link #FDMF_TYPE} a {@code fdmf/@version} prázdná (schéma protokolu oba
 * atributy vyžaduje), element {@code package/info} chybí. Zatím ho vytváří jen CLI, GUI hlásí chybu jako dřív.
 */
public final class UnrecognizedPackage {

    /** Hodnota {@code fdmf/@type} v XML protokolu (typy jsou v protokolu česky, např. „Monografie“). */
    public static final String FDMF_TYPE = "Neurčeno";
    /** Hodnota {@code fdmf/@version} v XML protokolu: verze není známá, schéma ale atribut vyžaduje. */
    public static final String FDMF_VERSION = "";

    public static final String SECTION_NAME = "Rozpoznání balíku";
    public static final String SECTION_DESCRIPTION = "Určení typu dokumentu a verze DMF, podle kterých se balík validuje";
    public static final String RULE_NAME = "PACKAGE_RECOGNIZED";
    public static final String RULE_DESCRIPTION = "V adresáři musí být balíček v předepsaném formátu, z něhož jde určit typ dokumentu a verzi DMF, pro kterou je definována fDMF.";

    private UnrecognizedPackage() {
    }

    /**
     * @param reason důvod, proč typ nebo verzi nejde určit (hláška detektoru DMF nebo chybějící fDMF); bude textem
     *               jediné chyby protokolu
     * @return validátor, jehož {@link Validator#run} vytvoří textový a XML protokol s jedinou chybou; při spuštění
     * je třeba předat {@code dmfUsed == null}
     */
    public static Validator buildValidator(String reason) {
        RulesSection section = new RulesSection(0, SECTION_NAME, SECTION_DESCRIPTION);
        ValidationFunction function = new ValidationFunction(RULE_NAME, null, null) {
            @Override
            public ValidationResult validate() {
                ValidationResult result = new ValidationResult();
                result.addError(new ValidationProblem(Level.ERROR, reason));
                return result;
            }
        };
        Rule rule = new Rule(0, 0, RULE_NAME, RULE_DESCRIPTION, function);
        Map<RulesSection, List<Rule>> rules = new HashMap<>();
        rules.put(section, Collections.singletonList(rule));
        return new Validator(Collections.singletonList(section), rules);
    }
}
