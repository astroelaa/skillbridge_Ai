import React from "react";
import { createRoot } from "react-dom/client";

import App from "./App.jsx";
import "./styles.css";

/*
 * The harness entry.
 *
 * It mounts the three deliverable modules and nothing else. There is no
 * router, no design system and no provider configuration in this file, and
 * none may be added to it.
 */
createRoot(document.getElementById("root")).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>,
);
