package com.auditlens.detection;

import java.io.IOException;
import java.nio.file.Path;

/** Configuration boundary; detection itself does not depend on YAML. */
public interface RuleLoader {
    Rules.RuleSet load(Path path) throws IOException;
}
