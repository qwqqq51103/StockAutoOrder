package StockMainAction.devtools.workflow.domain;

import java.nio.file.Path;
import java.util.Objects;

public record ProjectDescriptor(String name, Path root, String displayName, String projectType, boolean readOnly) {
    public ProjectDescriptor {
        name = Objects.requireNonNull(name, "name");
        root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
        displayName = Objects.requireNonNull(displayName, "displayName");
        projectType = Objects.requireNonNull(projectType, "projectType");
    }
}
