import "dotenv/config";
import express from "express";

const isVercel = process.env.VERCEL === "1" || Boolean(process.env.VERCEL_ENV);
let app;

if (isVercel) {
  const { createVercelPreview } = await import("./vercel-preview.js");
  app = createVercelPreview(express);
} else {
  await import("./standalone.js");
}

export default app;
