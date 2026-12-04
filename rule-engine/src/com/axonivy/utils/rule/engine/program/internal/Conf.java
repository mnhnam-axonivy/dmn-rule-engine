package com.axonivy.utils.rule.engine.program.internal;

/** Keys of the element configuration, as stored in the process. */
public interface Conf {
  /** Selected decision: <code>model#decision</code>, or <code>model</code> for all decisions of the model. */
  String DECISION = "decision";
  /** Separates model and decision in the value of {@link #DECISION}. */
  String SEPARATOR = "#";
  /** The object the inputs come from, e.g. <code>in.invoice</code>: each input reads the field with its name. */
  String INPUT = "input";
  /** The object the results go to, e.g. <code>in.invoice</code>: each result fills the field with its name. */
  String OUTPUT = "output";
}
