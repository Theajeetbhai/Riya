/**
 * Performs lightweight live web research via DuckDuckGo Instant Answer + Wikipedia summary APIs.
 */
export async function searchWeb(query, fetchImpl = fetch) {
  if (!query || !query.trim()) {
    throw new Error("Search query is required.");
  }

  const trimmed = query.trim();
  const results = [];

  try {
    const ddgUrl = `https://api.duckduckgo.com/?q=${encodeURIComponent(
      trimmed
    )}&format=json&no_html=1&skip_disambig=1`;
    const ddgRes = await fetchImpl(ddgUrl);
    if (ddgRes.ok) {
      const ddg = await ddgRes.json();
      if (ddg.AbstractText) {
        results.push({
          source: ddg.AbstractSource || "DuckDuckGo",
          title: ddg.Heading || trimmed,
          snippet: ddg.AbstractText,
          url: ddg.AbstractURL || "",
        });
      }
      if (Array.isArray(ddg.RelatedTopics)) {
        for (const topic of ddg.RelatedTopics.slice(0, 3)) {
          if (topic?.Text) {
            results.push({
              source: "DuckDuckGo",
              title: topic.Text.split(" - ")[0],
              snippet: topic.Text,
              url: topic.FirstURL || "",
            });
          }
        }
      }
    }
  } catch {
    // Continue to Wikipedia fallback
  }

  if (results.length === 0) {
    try {
      const wikiSearchUrl = `https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(
        trimmed
      )}&utf8=&format=json&srlimit=3`;
      const wikiRes = await fetchImpl(wikiSearchUrl);
      if (wikiRes.ok) {
        const wikiData = await wikiRes.json();
        const items = wikiData?.query?.search || [];
        for (const item of items) {
          results.push({
            source: "Wikipedia",
            title: item.title,
            snippet: String(item.snippet || "").replace(/<[^>]+>/g, ""),
            url: `https://en.wikipedia.org/wiki/${encodeURIComponent(item.title.replace(/ /g, "_"))}`,
          });
        }
      }
    } catch {
      // Handled below
    }
  }

  return {
    query: trimmed,
    count: results.length,
    results,
  };
}
