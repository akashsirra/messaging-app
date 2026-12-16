// Preview is opt-in and is never allowed to fall back to another project's URL.
const pooledNeon = /^ep-[a-z0-9-]+-pooler\.(?:c-[0-9]+\.)?[a-z0-9-]+\.(aws|azure|gcp)\.neon\.tech$/i;

export function previewDatabaseUrl(env = process.env) {
  if (env.VERCEL_ENV !== "preview" || !env.DAMN_PREVIEW_DATABASE_URL) return null;
  try {
    const url = new URL(env.DAMN_PREVIEW_DATABASE_URL);
    const modes = url.searchParams.getAll("sslmode");
    const binding = url.searchParams.getAll("channel_binding");
    if (!["postgres:", "postgresql:"].includes(url.protocol) || !url.hostname ||
        !url.username || !url.password || url.pathname.length < 2 ||
        modes.length !== 1 || binding.length > 1 ||
        (binding.length && !["require", "prefer"].includes(binding[0]))) return null;
    // Neon injects require mode on pooled URLs; pg applies peer and hostname verification.
    const managedNeon = pooledNeon.test(url.hostname) && (!url.port || url.port === "5432");
    if (modes[0] !== "verify-full" && !(modes[0] === "require" && managedNeon)) return null;
    // Use pg's explicit peer verification options instead of query-string SSL overrides.
    for (const param of ["sslmode", "sslcert", "sslkey", "sslrootcert", "ssl", "uselibpqcompat", "channel_binding"]) {
      url.searchParams.delete(param);
    }
    return url.toString();
  } catch {
    return null;
  }
}
