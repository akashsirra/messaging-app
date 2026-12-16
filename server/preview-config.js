// Preview is opt-in and is never allowed to fall back to another project's URL.
export function previewDatabaseUrl(env = process.env) {
  if (env.VERCEL_ENV !== "preview" || !env.DAMN_PREVIEW_DATABASE_URL) return null;
  try {
    const url = new URL(env.DAMN_PREVIEW_DATABASE_URL);
    if (!["postgres:", "postgresql:"].includes(url.protocol) || !url.hostname ||
        !url.username || !url.password || url.pathname.length < 2 ||
        url.searchParams.getAll("sslmode").length !== 1 ||
        url.searchParams.get("sslmode") !== "verify-full") return null;
    // Use pg's explicit peer verification options instead of query-string SSL overrides.
    for (const param of ["sslmode", "sslcert", "sslkey", "sslrootcert", "ssl", "uselibpqcompat"]) {
      url.searchParams.delete(param);
    }
    return url.toString();
  } catch {
    return null;
  }
}
