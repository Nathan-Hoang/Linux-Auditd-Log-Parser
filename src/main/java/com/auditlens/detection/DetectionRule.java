package com.auditlens.detection;

/** Polymorphic evaluation boundary. Implementations keep all per-run state local. */
public interface DetectionRule {
    String id();
    void evaluate(DetectionContext context, FindingSink sink);
    interface FindingSink {
        void emit(Finding finding);
        void excluded(String ruleId);
    }
}
