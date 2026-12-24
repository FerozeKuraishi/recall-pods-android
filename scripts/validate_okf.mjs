#!/usr/bin/env node
/**
 * OKF v0.2 Conformance & AIDLC Quality Gate Validator (Zero-Dependency Node.js CLI).
 *
 * Separates checks into two distinct layers:
 *   --mode okf   : Official Open Knowledge Format (v0.2) specification compliance.
 *   --mode aidlc : AIDLC reference integrity, anchor resolution, diagram sync,
 *                  schema/work-unit consistency, and unsupported completion claims.
 *   --mode all   : Runs both layers (default).
 */

import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

function walkMarkdownFiles(dir, results = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      walkMarkdownFiles(fullPath, results);
    } else if (entry.isFile() && entry.name.endsWith(".md")) {
      results.push(fullPath);
    }
  }
  return results.sort();
}

function parseFrontmatter(text) {
  const errors = [];
  if (!text.startsWith("---\n") && !text.startsWith("---\r\n")) {
    return { fm: null, body: text, errors: ["Missing opening YAML frontmatter delimiter '---'"] };
  }

  const lines = text.split(/\r?\n/);
  let endIdx = -1;
  for (let i = 1; i < lines.length; i++) {
    if (lines[i].trim() === "---") {
      endIdx = i;
      break;
    }
  }
  if (endIdx === -1) {
    return { fm: null, body: text, errors: ["Missing closing YAML frontmatter delimiter '---'"] };
  }

  const fmLines = lines.slice(1, endIdx);
  const body = lines.slice(endIdx + 1).join("\n");

  const data = {};
  let currentKey = null;
  let currentSubdict = null;
  let currentList = null;

  for (let rawLine of fmLines) {
    const stripped = rawLine.trim();
    if (!stripped || stripped.startsWith("#")) continue;

    if (rawLine.includes(" #") && !stripped.startsWith('"') && !stripped.startsWith("'")) {
      rawLine = rawLine.split(" #")[0];
    }

    const indent = rawLine.length - rawLine.trimStart().length;
    const line = rawLine.trim();

    if (indent === 0) {
      currentSubdict = null;
      currentList = null;
      const colonIdx = line.indexOf(":");
      if (colonIdx === -1) {
        errors.push(`Invalid frontmatter line: ${rawLine}`);
        continue;
      }
      const k = line.slice(0, colonIdx).trim();
      const v = line.slice(colonIdx + 1).trim().replace(/^['"]|['"]$/g, "");
      currentKey = k;
      data[k] = v === "" ? null : v;
    } else if (indent >= 2 && currentKey !== null) {
      if (line.startsWith("- ")) {
        const itemStr = line.slice(2).trim();
        if (data[currentKey] === null) data[currentKey] = [];
        if (!Array.isArray(data[currentKey])) {
          errors.push(`Key '${currentKey}' mixes list and scalar/dict values`);
          continue;
        }
        currentList = data[currentKey];
        const colonIdx = itemStr.indexOf(":");
        if (colonIdx !== -1) {
          const ik = itemStr.slice(0, colonIdx).trim();
          const iv = itemStr.slice(colonIdx + 1).trim().replace(/^['"]|['"]$/g, "");
          const obj = { [ik]: iv };
          currentList.push(obj);
          currentSubdict = obj;
        } else {
          currentList.push(itemStr.replace(/^['"]|['"]$/g, ""));
          currentSubdict = null;
        }
      } else if (line.includes(":")) {
        const colonIdx = line.indexOf(":");
        const ik = line.slice(0, colonIdx).trim();
        const iv = line.slice(colonIdx + 1).trim().replace(/^['"]|['"]$/g, "");
        if (currentList !== null && currentSubdict !== null) {
          currentSubdict[ik] = iv;
        } else {
          if (data[currentKey] === null) data[currentKey] = {};
          if (typeof data[currentKey] === "object" && !Array.isArray(data[currentKey])) {
            data[currentKey][ik] = iv;
          }
        }
      }
    }
  }

  return { fm: data, body, errors };
}

function githubSlug(headingText) {
  return headingText
    .replace(/<[^>]+>/g, "")
    .trim()
    .toLowerCase()
    .replace(/[^\w\s-]/g, "")
    .replace(/\s+/g, "-");
}

function collectAnchors(mdText) {
  const anchors = new Set();
  for (const match of mdText.matchAll(/<a\s+id=["']([^"']+)["']\s*>/gi)) {
    anchors.add(match[1]);
  }
  for (const match of mdText.matchAll(/^#{1,6}\s+(.+)$/gm)) {
    const slug = githubSlug(match[1]);
    if (slug) anchors.add(slug);
  }
  return anchors;
}

function isOkfBundleFile(filePath) {
  const base = path.basename(filePath);
  return (
    base === "index.md" ||
    base.endsWith(".okf.md") ||
    base.endsWith(".excalidraw.md")
  );
}

function validateOkfFile(filePath, rootDir) {
  const issues = [];
  if (!isOkfBundleFile(filePath)) {
    return issues;
  }
  const rel = path.relative(rootDir, filePath).replace(/\\/g, "/");
  const text = fs.readFileSync(filePath, "utf8");
  const hasFrontmatter = text.startsWith("---\n") || text.startsWith("---\r\n");

  if (path.basename(filePath) === "index.md" && !hasFrontmatter) {
    // Subdirectory index.md without frontmatter is valid in OKF v0.2
    const links = [...text.matchAll(/\[([^\]]+)\]\(([^)]+)\)/g)];
    if (links.length === 0) {
      issues.push(`[OKF] ${rel}: index.md must contain Markdown navigation links`);
    }
    return issues;
  }

  const { fm, body, errors } = parseFrontmatter(text);

  for (const err of errors) issues.push(`[OKF] ${rel}: ${err}`);
  if (!fm) return issues;

  if (path.basename(filePath) === "index.md") {
    const extraKeys = Object.keys(fm).filter((k) => k !== "okf_version");
    if (extraKeys.length > 0) {
      issues.push(
        `[OKF] ${rel}: index.md frontmatter must only declare 'okf_version' (found extra keys: ${extraKeys.join(", ")})`
      );
    }
    if (fm.okf_version !== "0.2") {
      issues.push(`[OKF] ${rel}: index.md must declare okf_version: "0.2"`);
    }
    const links = [...body.matchAll(/\[([^\]]+)\]\(([^)]+)\)/g)];
    if (links.length === 0) {
      issues.push(`[OKF] ${rel}: index.md must contain Markdown navigation links`);
    }
    return issues;
  }

  if (!fm.type) {
    issues.push(`[OKF] ${rel}: Missing mandatory OKF frontmatter field 'type'`);
  }

  for (const rec of ["title", "description", "resource", "tags"]) {
    if (!fm[rec]) {
      issues.push(`[OKF] ${rel}: Missing recommended OKF frontmatter field '${rec}'`);
    }
  }

  if ("generated.at" in fm || "generated.by" in fm) {
    issues.push(
      `[OKF] ${rel}: Uses flat 'generated.*' key; OKF v0.2 requires nested 'generated: { by, at }' object`
    );
  }

  if ("generated" in fm) {
    const gen = fm.generated;
    if (!gen || typeof gen !== "object" || Array.isArray(gen) || !gen.by || !gen.at) {
      issues.push(`[OKF] ${rel}: 'generated' must be a nested object containing 'by' and 'at'`);
    }
  }

  if ("sources" in fm && fm.sources !== null) {
    if (!Array.isArray(fm.sources)) {
      issues.push(`[OKF] ${rel}: 'sources' must be a list of source objects`);
    } else {
      fm.sources.forEach((src, idx) => {
        if (!src || typeof src !== "object" || !src.resource) {
          issues.push(
            `[OKF] ${rel}: sources[${idx}] must be an object containing a non-empty 'resource' key`
          );
        } else {
          const srcRes = src.resource;
          if (!/^(https?:\/\/|urn:|postgresql:\/\/)/.test(srcRes)) {
            const targetPath = path.resolve(path.dirname(filePath), srcRes.split("#")[0]);
            if (!fs.existsSync(targetPath)) {
              issues.push(
                `[OKF] ${rel}: sources[${idx}].resource '${srcRes}' does not resolve to an existing file`
              );
            }
          }
        }
      });
    }
  }

  return issues;
}

function validateAidlcFile(filePath, rootDir, anchorCache) {
  const issues = [];
  const rel = path.relative(rootDir, filePath).replace(/\\/g, "/");
  const text = fs.readFileSync(filePath, "utf8");
  const hasFrontmatter = text.startsWith("---\n") || text.startsWith("---\r\n");
  const parsed = hasFrontmatter ? parseFrontmatter(text) : { fm: {}, body: text };
  const fm = parsed.fm || {};
  const body = parsed.body;

  const isTemplate = rel.startsWith("templates/");
  const bodyWithoutFences = body
    .replace(/````[\s\S]*?````/g, "")
    .replace(/```[\s\S]*?```/g, "")
    .replace(/`[^`\r\n]+`/g, "");

  // 1. Verify all Markdown links and #anchors resolve
  for (const match of bodyWithoutFences.matchAll(/\[([^\]]+)\]\(([^)]+)\)/g)) {
    const href = match[2].trim();
    if (/^(https?:\/\/|mailto:|grafana:\/\/)/.test(href)) continue;

    const [filePart, anchorPart] = href.split("#");
    const targetFile = filePart
      ? path.resolve(path.dirname(filePath), filePart)
      : path.resolve(filePath);

    if (!fs.existsSync(targetFile)) {
      issues.push(`[AIDLC-LINK] ${rel}: Broken relative link '${href}'`);
      continue;
    }

    if (anchorPart) {
      if (!anchorCache.has(targetFile)) {
        anchorCache.set(targetFile, collectAnchors(fs.readFileSync(targetFile, "utf8")));
      }
      const anchors = anchorCache.get(targetFile);
      if (!anchors.has(anchorPart)) {
        issues.push(
          `[AIDLC-ANCHOR] ${rel}: Unresolved anchor '#${anchorPart}' in '${href}'`
        );
      }
    }
  }

  // 2. Verify blank templates do not claim completion/approval
  if (isTemplate && path.basename(filePath) !== "index.md") {
    const aidlcMeta = fm.aidlc || {};
    const badStatuses = new Set(["approved", "accepted", "completed", "passing", "production", "active"]);
    if (aidlcMeta.status && badStatuses.has(aidlcMeta.status)) {
      issues.push(
        `[AIDLC-TEMPLATE] ${rel}: Blank template must not default to aidlc.status='${aidlcMeta.status}'`
      );
    }
    if (/^\s*[*-]\s+\[[xX]\]\s+/m.test(body)) {
      issues.push(`[AIDLC-TEMPLATE] ${rel}: Blank template contains pre-checked completion boxes '[x]'`);
    }
    if (/\*\*Status:\*\*\s+`(completed|passing|accepted|approved)`/.test(body)) {
      issues.push(`[AIDLC-TEMPLATE] ${rel}: Blank template contains item marked completed/passing/accepted`);
    }
  }

  // 3. Build Plan checks: Mermaid WU nodes vs defined WU sections & completion gates
  if (fm.type === "build-plan") {
    const mermaidWus = new Set([...body.matchAll(/\bWU-(\d+)\b/g)].map((m) => m[1]));
    const definedWus = new Set([...body.matchAll(/<a\s+id=["']wu-(\d+)["']\s*>/gi)].map((m) => m[1]));
    for (const wu of mermaidWus) {
      if (!definedWus.has(wu)) {
        issues.push(
          `[AIDLC-CONSISTENCY] ${rel}: Work unit WU-${wu} appears in diagram/text but lacks '<a id="wu-${wu}">' section`
        );
      }
    }
    const sections = body.split(/^###\s+/m).slice(1);
    for (const sec of sections) {
      if (sec.includes("**Status:** `completed`") && /^\s*[*-]\s+\[\s\]\s+/m.test(sec)) {
        issues.push(
          `[AIDLC-GATE] ${rel}: Work unit marked 'completed' still has unchecked gate criteria '[ ]'`
        );
      }
    }
  }

  // 4. Data Schema checks: erDiagram entities & columns vs Table Specifications
  if (fm.type === "data-schema") {
    const erMatch = body.match(/```mermaid\s+erDiagram([\s\S]*?)```/);
    if (erMatch) {
      const erBlock = erMatch[1];
      for (const entMatch of erBlock.matchAll(/\b([A-Z0-9_]+)\s*\{([^}]*)\}/g)) {
        const entName = entMatch[1];
        const attrLines = entMatch[2].trim().split(/\r?\n/);
        const erCols = [];
        for (const al of attrLines) {
          const parts = al.trim().split(/\s+/);
          if (parts.length >= 2) erCols.push(parts[1]);
        }

        const secRegex = new RegExp(
          `###\\s+[^\\n]*\\(\`?${entName}\`?\\)([\\s\\S]*?)(?=\\n###\\s+|\\n##\\s+|$)`
        );
        const secMatch = body.match(secRegex);
        if (!secMatch) {
          issues.push(
            `[AIDLC-SCHEMA] ${rel}: erDiagram entity '${entName}' has no matching Table Specification section`
          );
        } else {
          const secText = secMatch[1];
          const tableCols = new Set(
            [...secText.matchAll(/^\|\s*`([a-z0-9_]+)`\s*\|/gm)].map((m) => m[1])
          );
          for (const col of erCols) {
            if (!tableCols.has(col)) {
              issues.push(
                `[AIDLC-SCHEMA] ${rel}: Entity '${entName}' column '${col}' in erDiagram is missing from its column dictionary`
              );
            }
          }
        }
      }
    }
  }

  // 5. Live-Ops checks: Percentage queries must have denominator & all metrics must be in catalog
  if (fm.type === "live-ops") {
    const catalogMetrics = new Set(
      [...body.matchAll(/^\|\s*`([a-z0-9_<>]+_(?:total|seconds|rows))`\s*\|/gm)].map((m) => m[1])
    );
    const catalogWithBuckets = new Set(catalogMetrics);
    for (const m of catalogMetrics) {
      if (m.endsWith("_seconds")) catalogWithBuckets.add(`${m}_bucket`);
    }

    for (const line of body.split(/\r?\n/)) {
      if (line.includes("|") && (line.includes("rate(") || line.includes("max(") || line.includes("histogram_quantile("))) {
        const cols = line
          .trim()
          .replace(/^\||\|$/g, "")
          .split("|")
          .map((c) => c.trim());
        let queryCol = "";
        for (const c of cols) {
          if ((c.includes("rate(") || c.includes("max(") || c.includes("histogram_quantile(")) && c.startsWith("`")) {
            queryCol = c.replace(/^`|`$/g, "");
            break;
          }
        }
        if (!queryCol) continue;

        if ((line.includes("%") || line.toLowerCase().includes("percentage")) && !queryCol.includes("/")) {
          issues.push(
            `[AIDLC-METRICS] ${rel}: Percentage metric query '${queryCol}' lacks a denominator ('/')`
          );
        }

        const usedMetrics = [
          ...queryCol.matchAll(/([a-z0-9_<>]+_(?:total|seconds_bucket|seconds|rows))/g),
        ].map((m) => m[1]);
        for (const um of usedMetrics) {
          if (!catalogWithBuckets.has(um)) {
            issues.push(
              `[AIDLC-METRICS] ${rel}: Query references metric '${um}' which is missing from Section 3 Instrumentation Catalog`
            );
          }
        }
      }
    }
  }

  // 6. Diagram Board (.excalidraw.md) checks: No duplicate Mermaid block & verify node/edge counts
  if (fm.type === "diagram-board") {
    if (body.includes("```mermaid")) {
      issues.push(
        `[AIDLC-DIAGRAM] ${rel}: Contains a duplicate '\`\`\`mermaid' block; reference 'canonical_diagram_ref' in parent spec instead`
      );
    }
    const aidlcMeta = fm.aidlc || {};
    const syncStatus = aidlcMeta.sync_status;
    const expNodes = Number.parseInt(aidlcMeta.expected_node_count || "0", 10);
    const expEdges = Number.parseInt(aidlcMeta.expected_edge_count || "0", 10);

    const jsonMatch = body.match(/```json\s*(\{[\s\S]*?\})\s*```/);
    if (!jsonMatch) {
      issues.push(`[AIDLC-DIAGRAM] ${rel}: Missing Excalidraw JSON block in ## Drawing`);
    } else {
      try {
        const scene = JSON.parse(jsonMatch[1]);
        const elements = (scene.elements || []).filter((el) => !el.isDeleted);
        const actualNodes = elements.filter((el) =>
          ["rectangle", "diamond", "ellipse"].includes(el.type)
        ).length;
        const actualEdges = elements.filter((el) => el.type === "arrow").length;

        if (actualNodes !== expNodes || actualEdges !== expEdges) {
          issues.push(
            `[AIDLC-DIAGRAM] ${rel}: Canvas has ${actualNodes} nodes and ${actualEdges} edges, but frontmatter expects ${expNodes} nodes and ${expEdges} edges`
          );
        }
        if (syncStatus === "synced" && isTemplate) {
          issues.push(
            `[AIDLC-DIAGRAM] ${rel}: Blank template diagram board must not claim sync_status='synced'`
          );
        }
      } catch (err) {
        issues.push(`[AIDLC-DIAGRAM] ${rel}: Invalid Excalidraw JSON: ${err.message}`);
      }
    }
  }

  return issues;
}

function main() {
  const args = process.argv.slice(2);
  let mode = "all";
  let rootDir = path.resolve(__dirname, "..");

  for (let i = 0; i < args.length; i++) {
    if (args[i] === "--mode" && args[i + 1]) {
      mode = args[++i];
      if (!["okf", "aidlc", "all"].includes(mode)) {
        console.error(`Unsupported --mode value: ${mode}`);
        process.exit(1);
      }
    } else if (args[i] === "--root" && args[i + 1]) {
      rootDir = path.resolve(args[++i]);
    } else {
      console.error(`Unknown argument: ${args[i]}`);
      process.exit(1);
    }
  }

  const mdFiles = walkMarkdownFiles(rootDir);
  const okfIssues = [];
  const aidlcIssues = [];
  const anchorCache = new Map();

  for (const filePath of mdFiles) {
    if (mode === "okf" || mode === "all") {
      okfIssues.push(...validateOkfFile(filePath, rootDir));
    }
    if (mode === "aidlc" || mode === "all") {
      aidlcIssues.push(...validateAidlcFile(filePath, rootDir, anchorCache));
    }
  }

  console.log(`Scanned ${mdFiles.length} Markdown files in ${rootDir}`);
  if (mode === "okf" || mode === "all") {
    console.log(`  OKF v0.2 Conformance Issues : ${okfIssues.length}`);
    for (const issue of okfIssues) console.log(`    - ${issue}`);
  }
  if (mode === "aidlc" || mode === "all") {
    console.log(`  AIDLC Quality & Link Issues : ${aidlcIssues.length}`);
    for (const issue of aidlcIssues) console.log(`    - ${issue}`);
  }

  const total = okfIssues.length + aidlcIssues.length;
  if (total > 0) {
    console.log(`\nFAILED with ${total} issue(s).`);
    process.exit(1);
  }
  console.log("\nPASSED: All OKF v0.2 and AIDLC checks succeeded with 0 issues.");
}

main();
