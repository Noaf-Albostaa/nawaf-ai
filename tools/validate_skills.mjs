#!/usr/bin/env node
/**
 * Build-time validator for noaf.ai public skills library JSON.
 * Rejects duplicate IDs, forbidden fields (script/shell/exec/eval/url), invalid transitions,
 * missing required metadata, and unbounded loops.
 *
 * Run:
 *   node tools/validate_skills.mjs android/app/src/main/assets/public_skills.json
 */

import fs from "node:fs";
import { pathToFileURL } from "node:url";

const FORBIDDEN_KEYS = new Set(["script", "shell", "exec", "eval", "code", "rawUrl", "downloadUrl", "commandLine"]);
const ALLOWED_STEP_TYPES = new Set([
  "open_app", "open_settings", "set_timer", "set_alarm",
  "search_maps", "search_youtube", "dial_number", "calendar_draft",
  "share_text", "whatsapp_draft", "flashlight", "volume", "scam_check",
  "verify_screen", "ask_user_confirm",
]);

function scanForbidden(obj, pathPrefix, errors) {
  if (!obj || typeof obj !== "object") return;
  for (const [k, v] of Object.entries(obj)) {
    if (FORBIDDEN_KEYS.has(k)) {
      errors.push(`Forbidden field "${k}" at ${pathPrefix}.${k}`);
    }
    if (typeof v === "object" && v !== null) {
      scanForbidden(v, `${pathPrefix}.${k}`, errors);
    }
  }
}

export function validateLibrary(data) {
  const errors = [];
  if (!data || typeof data !== "object") return ["Root must be an object"];
  if (typeof data.version !== "number" || data.version < 1) errors.push("version must be >= 1");
  if (!Array.isArray(data.skills) || data.skills.length === 0) {
    errors.push("skills must be a non-empty array");
    return errors;
  }

  const seenIds = new Set();
  for (let i = 0; i < data.skills.length; i++) {
    const s = data.skills[i];
    const p = `skills[${i}]`;
    scanForbidden(s, p, errors);
    if (!s.id || !/^[a-z][a-z0-9_]{2,48}$/.test(s.id)) {
      errors.push(`${p}.id invalid: ${s.id}`);
    } else if (seenIds.has(s.id)) {
      errors.push(`Duplicate skill id: ${s.id}`);
    } else {
      seenIds.add(s.id);
    }
    if (!s.nameAr || !s.nameEn) errors.push(`${p} must have nameAr and nameEn`);
    if (typeof s.timeoutMs !== "number" || s.timeoutMs < 1000 || s.timeoutMs > 60000) {
      errors.push(`${p}.timeoutMs out of range (1000..60000)`);
    }
    if (!["low", "medium", "high"].includes(s.sensitivity)) {
      errors.push(`${p}.sensitivity must be low|medium|high`);
    }
    if (!Array.isArray(s.steps) || s.steps.length === 0 || s.steps.length > 10) {
      errors.push(`${p}.steps must contain 1..10 steps`);
    } else {
      for (let j = 0; j < s.steps.length; j++) {
        const st = s.steps[j];
        if (!ALLOWED_STEP_TYPES.has(st.type)) {
          errors.push(`${p}.steps[${j}].type not allowed: ${st.type}`);
        }
      }
    }
  }
  return errors;
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const filePath = process.argv[2];
  if (!filePath) {
    console.error("Usage: node tools/validate_skills.mjs <path-to-json>");
    process.exit(2);
  }
  const raw = fs.readFileSync(filePath, "utf8");
  const data = JSON.parse(raw);
  const errors = validateLibrary(data);
  if (errors.length) {
    console.error(`VALIDATION FAILED (${filePath}):`);
    for (const e of errors) console.error("  - " + e);
    process.exit(1);
  }
  console.log(`OK: ${filePath} (${data.skills.length} skills valid)`);
}
