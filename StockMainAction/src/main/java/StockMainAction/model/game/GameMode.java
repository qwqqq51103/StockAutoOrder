package StockMainAction.model.game;

public enum GameMode {
    BEGINNER("休閒對戰", false),
    PRO("競技對戰", false),
    SANDBOX("沙盒觀察", true);

    private final String displayName;
    private final boolean sandboxToolsEnabled;

    GameMode(String displayName, boolean sandboxToolsEnabled) {
        this.displayName = displayName;
        this.sandboxToolsEnabled = sandboxToolsEnabled;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isSandboxToolsEnabled() {
        return sandboxToolsEnabled;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
