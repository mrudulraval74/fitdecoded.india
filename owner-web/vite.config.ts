import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// base "./" lets the built site live in any folder (Netlify, Vercel, GitHub Pages, Cloudflare Pages).
export default defineConfig({ plugins: [react()], base: "./" });
