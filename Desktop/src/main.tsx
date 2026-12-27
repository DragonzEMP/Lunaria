import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { applyPaletteToDocument, defaultPaletteId, getPaletteById } from "@lunaria/core";
import App from "./App";
import "./index.css";

applyPaletteToDocument(getPaletteById(defaultPaletteId));

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);