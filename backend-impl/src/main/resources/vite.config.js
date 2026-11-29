import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

/**
 * The harness build.
 *
 * There is no Tailwind here and no router: the harness is a plain page that
 * mounts the three deliverable modules and gives one button per state. The
 * base URL of the AI API is read by the harness from VITE_AI_API_BASE; there
 * is no provider configuration of any kind in this file, and none may be
 * added to it.
 *
 * THE PORT IS 5178, AND IT IS THE PORT OF THE README
 *
 * The backend answers on 8081 and allows the origins of THIS server (see
 * backend-impl/src/main/resources/application.yml). `strictPort` is on, so
 * that the server either comes up on 5178 — the address the README and the
 * CORS configuration name — or it fails and says that the port is taken.
 * A server that quietly moved to 5179 would leave a person staring at a
 * browser error about CORS.
 */
export default defineConfig({
  plugins: [react()],
  server: {
    host: "127.0.0.1",
    port: 5178,
    strictPort: true,
  },
  preview: {
    host: "127.0.0.1",
    port: 5179,
    strictPort: true,
  },
  build: {
    outDir: "dist",
    emptyOutDir: true,
  },
});
