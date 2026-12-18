package com.axonivy.utils.dmn.rule.engine.jit;

import static org.kie.dmn.validation.DMNValidator.Validation.ANALYZE_DECISION_TABLE;
import static org.kie.dmn.validation.DMNValidator.Validation.VALIDATE_COMPILATION;
import static org.kie.dmn.validation.DMNValidator.Validation.VALIDATE_MODEL;
import static org.kie.dmn.validation.DMNValidator.Validation.VALIDATE_SCHEMA;

import java.io.StringReader;
import java.util.List;

import org.kie.dmn.api.core.DMNMessage;
import org.kie.dmn.core.compiler.profiles.ExtendedDMNProfile;
import org.kie.dmn.validation.DMNValidator;
import org.kie.dmn.validation.DMNValidatorFactory;

import com.axonivy.utils.dmn.rule.engine.engine.entity.DmnMessage;
import com.axonivy.utils.dmn.rule.engine.engine.internal.KieClassLoader;
import com.axonivy.utils.dmn.rule.engine.utils.DmnMessageUtils;

public final class JitDmnModelValidator {

  /** Lazy, so that KIE creates it inside {@link KieClassLoader#run}. */
  private static final class Validator {
    static final DMNValidator INSTANCE = DMNValidatorFactory.newValidator(List.of(new ExtendedDMNProfile()));
  }

  public List<DmnMessage> validate(String dmn) {
    return KieClassLoader.run(() -> validateWithKie(dmn));
  }

  /** validateUsing compiles the model once; validate(Reader, ...) would compile it once per check. */
  private static List<DmnMessage> validateWithKie(String dmn) {
    var checks = Validator.INSTANCE.validateUsing(VALIDATE_SCHEMA, VALIDATE_MODEL, VALIDATE_COMPILATION,
        ANALYZE_DECISION_TABLE);
    List<DMNMessage> messages = checks.theseModels(new StringReader(dmn));
    return DmnMessageUtils.fromKie(messages);
  }
}
