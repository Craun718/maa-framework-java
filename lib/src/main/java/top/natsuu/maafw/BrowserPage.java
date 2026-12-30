package top.natsuu.maafw;

/** A browser tab discovered by {@link Toolkit#findBrowserPages(BrowserConnection)}. */
public record BrowserPage(String targetId, String title, String url) {
}
