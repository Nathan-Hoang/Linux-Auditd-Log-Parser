package com.auditlens.detection;

import com.auditlens.model.AuditEvent;
import java.util.*;

/** JavaFX-free orchestration. Findings and retained evidence are bounded and limits explicit. */
public final class DetectionService {
    public static final int MAX_FINDINGS = 5_000, MAX_EVIDENCE = 200;
    public record Report(String rulesSha256, int evaluatedRules, List<Finding> findings,
                         Map<String, Integer> excludedEvents, boolean outputLimited) {
        public Report { findings = List.copyOf(findings); excludedEvents = Map.copyOf(excludedEvents); }
    }
    private static final class LimitReached extends RuntimeException { }
    public Report analyze(List<AuditEvent> events, RuleCompiler.CompiledRuleSet rules) {
        var context = new DetectionContext(events);
        var findings = new ArrayList<Finding>();
        var excluded = new LinkedHashMap<String, Integer>();
        var sink = new DetectionRule.FindingSink() {
            @Override public void emit(Finding f) {
                if (findings.size() == MAX_FINDINGS) throw new LimitReached();
                findings.add(f);
            }
            @Override public void excluded(String id) { excluded.merge(id, 1, Integer::sum); }
        };
        boolean limited = false;
        int evaluated = 0;
        try { for (var rule : rules.rules()) { DetectionContext.checkCancelled(); rule.evaluate(context, sink); evaluated++; } }
        catch (LimitReached ex) { limited = true; }
        findings.sort(Comparator.comparing(Finding::lastObserved).thenComparing(Finding::ruleId)
            .thenComparingInt(f -> f.evidence().getFirst().sessionIndex()));
        return new Report(rules.source().sha256(), evaluated, findings, excluded, limited);
    }
}
