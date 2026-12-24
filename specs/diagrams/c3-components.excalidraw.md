---
type: diagram-board
title: "Recall Pods — Component Board"
description: "Excalidraw layout of the C3 package diagram."
resource: "../../app/src/main/java/app/recall/pods/"
excalidraw-plugin: parsed
tags:
  - excalidraw
  - diagram
aidlc:
  module_code: "POD"
  status: "active"
  diagram_category: "c3-component"
  canonical_diagram_ref: "../solution-design.okf.md#c3-component"
  sync_status: "synced"
  expected_node_count: 9
  expected_edge_count: 16
generated:
  by: "agent/claude-opus-5-6"
  at: "2026-12-24T18:01:00Z"
sources:
  - resource: "../solution-design.okf.md"
    description: "Owns the Mermaid diagram this board lays out"
---

# Recall Pods — Component Board

The [Mermaid diagram](../solution-design.okf.md#c3-component) is the source. This file stores a layout for the
Excalidraw extension in VS Code or Obsidian. Dashed red arrows are the imports that close a loop ([`POD-TD-01`](../tech-debt.okf.md#td-01)).

| Canvas id | Label | Diagram | Code |
| :--- | :--- | :--- | :--- |
| `^ui` | `ui` | [C3](../solution-design.okf.md#c3-component) | [`ui/`](../../app/src/main/java/app/recall/pods/ui/) |
| `^work` | `work` | [C3](../solution-design.okf.md#c3-component) | [`work/`](../../app/src/main/java/app/recall/pods/work/) |
| `^ai` | `ai` | [C3](../solution-design.okf.md#c3-component) | [`ai/`](../../app/src/main/java/app/recall/pods/ai/) |
| `^play` | `play` | [C3](../solution-design.okf.md#c3-component) | [`play/`](../../app/src/main/java/app/recall/pods/play/) |
| `^data` | `data` | [C3](../solution-design.okf.md#c3-component) | [`data/`](../../app/src/main/java/app/recall/pods/data/) |
| `^diag` | `diag` | [C3](../solution-design.okf.md#c3-component) | [`diag/`](../../app/src/main/java/app/recall/pods/diag/) |
| `^feed` | `feed` | [C3](../solution-design.okf.md#c3-component) | [`feed/`](../../app/src/main/java/app/recall/pods/feed/) |
| `^policy` | `policy` | [C3](../solution-design.okf.md#c3-component) | [`policy/`](../../app/src/main/java/app/recall/pods/policy/) |
| `^model` | `model` | [C3](../solution-design.okf.md#c3-component) | [`model/`](../../app/src/main/java/app/recall/pods/model/) |

## Text Elements
ui
screens and state ^ui

work
background jobs ^work

ai
backends, Ask, summaries ^ai

play
playback ^play

data
store, sync, cleanup ^data

diag
logs and error text ^diag

feed
RSS and HTTP ^feed

policy
retention and network rules ^policy

model
data classes ^model

%%
## Drawing
```json
{
 "type": "excalidraw",
 "version": 2,
 "source": "https://excalidraw.com",
 "elements": [
  {
   "id": "rect-ui",
   "type": "rectangle",
   "x": 420,
   "y": 40,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1017,
   "version": 1,
   "versionNonce": 2017,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "ui"
    },
    {
     "type": "arrow",
     "id": "arrow-ui-work"
    },
    {
     "type": "arrow",
     "id": "arrow-ui-ai"
    },
    {
     "type": "arrow",
     "id": "arrow-ui-play"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "ui",
   "type": "text",
   "x": 428,
   "y": 60,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1018,
   "version": 1,
   "versionNonce": 2018,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "ui\nscreens and state",
   "rawText": "ui\nscreens and state",
   "originalText": "ui\nscreens and state",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-ui",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "rect-work",
   "type": "rectangle",
   "x": 120,
   "y": 190,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1019,
   "version": 1,
   "versionNonce": 2019,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "work"
    },
    {
     "type": "arrow",
     "id": "arrow-ui-work"
    },
    {
     "type": "arrow",
     "id": "arrow-work-ai"
    },
    {
     "type": "arrow",
     "id": "arrow-work-data"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "work",
   "type": "text",
   "x": 128,
   "y": 210,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1020,
   "version": 1,
   "versionNonce": 2020,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "work\nbackground jobs",
   "rawText": "work\nbackground jobs",
   "originalText": "work\nbackground jobs",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-work",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "rect-ai",
   "type": "rectangle",
   "x": 420,
   "y": 330,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1021,
   "version": 1,
   "versionNonce": 2021,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "ai"
    },
    {
     "type": "arrow",
     "id": "arrow-ui-ai"
    },
    {
     "type": "arrow",
     "id": "arrow-work-ai"
    },
    {
     "type": "arrow",
     "id": "arrow-ai-data"
    },
    {
     "type": "arrow",
     "id": "arrow-data-ai"
    },
    {
     "type": "arrow",
     "id": "arrow-diag-ai"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "ai",
   "type": "text",
   "x": 428,
   "y": 350,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1022,
   "version": 1,
   "versionNonce": 2022,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "ai\nbackends, Ask, summaries",
   "rawText": "ai\nbackends, Ask, summaries",
   "originalText": "ai\nbackends, Ask, summaries",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-ai",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "rect-play",
   "type": "rectangle",
   "x": 780,
   "y": 330,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1023,
   "version": 1,
   "versionNonce": 2023,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "play"
    },
    {
     "type": "arrow",
     "id": "arrow-ui-play"
    },
    {
     "type": "arrow",
     "id": "arrow-play-data"
    },
    {
     "type": "arrow",
     "id": "arrow-data-play"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "play",
   "type": "text",
   "x": 788,
   "y": 350,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1024,
   "version": 1,
   "versionNonce": 2024,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "play\nplayback",
   "rawText": "play\nplayback",
   "originalText": "play\nplayback",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-play",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "rect-data",
   "type": "rectangle",
   "x": 420,
   "y": 480,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1025,
   "version": 1,
   "versionNonce": 2025,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "data"
    },
    {
     "type": "arrow",
     "id": "arrow-work-data"
    },
    {
     "type": "arrow",
     "id": "arrow-ai-data"
    },
    {
     "type": "arrow",
     "id": "arrow-data-ai"
    },
    {
     "type": "arrow",
     "id": "arrow-play-data"
    },
    {
     "type": "arrow",
     "id": "arrow-data-play"
    },
    {
     "type": "arrow",
     "id": "arrow-data-diag"
    },
    {
     "type": "arrow",
     "id": "arrow-data-feed"
    },
    {
     "type": "arrow",
     "id": "arrow-data-policy"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "data",
   "type": "text",
   "x": 428,
   "y": 500,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1026,
   "version": 1,
   "versionNonce": 2026,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "data\nstore, sync, cleanup",
   "rawText": "data\nstore, sync, cleanup",
   "originalText": "data\nstore, sync, cleanup",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-data",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "rect-diag",
   "type": "rectangle",
   "x": 780,
   "y": 480,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1027,
   "version": 1,
   "versionNonce": 2027,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "diag"
    },
    {
     "type": "arrow",
     "id": "arrow-data-diag"
    },
    {
     "type": "arrow",
     "id": "arrow-diag-ai"
    },
    {
     "type": "arrow",
     "id": "arrow-diag-feed"
    },
    {
     "type": "arrow",
     "id": "arrow-diag-policy"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "diag",
   "type": "text",
   "x": 788,
   "y": 500,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1028,
   "version": 1,
   "versionNonce": 2028,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "diag\nlogs and error text",
   "rawText": "diag\nlogs and error text",
   "originalText": "diag\nlogs and error text",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-diag",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "rect-feed",
   "type": "rectangle",
   "x": 120,
   "y": 640,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1029,
   "version": 1,
   "versionNonce": 2029,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "feed"
    },
    {
     "type": "arrow",
     "id": "arrow-data-feed"
    },
    {
     "type": "arrow",
     "id": "arrow-diag-feed"
    },
    {
     "type": "arrow",
     "id": "arrow-feed-model"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "feed",
   "type": "text",
   "x": 128,
   "y": 660,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1030,
   "version": 1,
   "versionNonce": 2030,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "feed\nRSS and HTTP",
   "rawText": "feed\nRSS and HTTP",
   "originalText": "feed\nRSS and HTTP",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-feed",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "rect-policy",
   "type": "rectangle",
   "x": 780,
   "y": 640,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1031,
   "version": 1,
   "versionNonce": 2031,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "policy"
    },
    {
     "type": "arrow",
     "id": "arrow-data-policy"
    },
    {
     "type": "arrow",
     "id": "arrow-diag-policy"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "policy",
   "type": "text",
   "x": 788,
   "y": 660,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1032,
   "version": 1,
   "versionNonce": 2032,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "policy\nretention and network rules",
   "rawText": "policy\nretention and network rules",
   "originalText": "policy\nretention and network rules",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-policy",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "rect-model",
   "type": "rectangle",
   "x": 120,
   "y": 790,
   "width": 220,
   "height": 80,
   "angle": 0,
   "strokeColor": "#1971c2",
   "backgroundColor": "#d0ebff",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": {
    "type": 3
   },
   "seed": 1033,
   "version": 1,
   "versionNonce": 2033,
   "isDeleted": false,
   "boundElements": [
    {
     "type": "text",
     "id": "model"
    },
    {
     "type": "arrow",
     "id": "arrow-feed-model"
    }
   ],
   "updated": 1766592000000,
   "link": null,
   "locked": false
  },
  {
   "id": "model",
   "type": "text",
   "x": 128,
   "y": 810,
   "width": 204,
   "height": 40,
   "angle": 0,
   "strokeColor": "#1e1e1e",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1034,
   "version": 1,
   "versionNonce": 2034,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "fontSize": 16,
   "fontFamily": 2,
   "text": "model\ndata classes",
   "rawText": "model\ndata classes",
   "originalText": "model\ndata classes",
   "textAlign": "center",
   "verticalAlign": "middle",
   "containerId": "rect-model",
   "lineHeight": 1.25,
   "baseline": 34,
   "autoResize": true
  },
  {
   "id": "arrow-ui-work",
   "type": "arrow",
   "x": 438,
   "y": 126,
   "width": 116,
   "height": 58,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1001,
   "version": 1,
   "versionNonce": 2001,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     -116,
     58
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-ui",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-work",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-ui-ai",
   "type": "arrow",
   "x": 530,
   "y": 126,
   "width": 0,
   "height": 198,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1002,
   "version": 1,
   "versionNonce": 2002,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     0,
     198
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-ui",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-ai",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-ui-play",
   "type": "arrow",
   "x": 587,
   "y": 126,
   "width": 246,
   "height": 198,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1003,
   "version": 1,
   "versionNonce": 2003,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     246,
     198
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-ui",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-play",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-work-ai",
   "type": "arrow",
   "x": 329,
   "y": 276,
   "width": 103,
   "height": 48,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1004,
   "version": 1,
   "versionNonce": 2004,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     103,
     48
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-work",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-ai",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-work-data",
   "type": "arrow",
   "x": 278,
   "y": 276,
   "width": 205,
   "height": 198,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1005,
   "version": 1,
   "versionNonce": 2005,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     205,
     198
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-work",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-data",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-ai-data",
   "type": "arrow",
   "x": 544,
   "y": 416,
   "width": 0,
   "height": 58,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1006,
   "version": 1,
   "versionNonce": 2006,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     0,
     58
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-ai",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-data",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-data-ai",
   "type": "arrow",
   "x": 516,
   "y": 474,
   "width": 0,
   "height": 58,
   "angle": 0,
   "strokeColor": "#c92a2a",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "dashed",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1007,
   "version": 1,
   "versionNonce": 2007,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     0,
     -58
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-data",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-ai",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-play-data",
   "type": "arrow",
   "x": 780,
   "y": 402,
   "width": 139,
   "height": 58,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1008,
   "version": 1,
   "versionNonce": 2008,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     -139,
     58
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-play",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-data",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-data-play",
   "type": "arrow",
   "x": 640,
   "y": 488,
   "width": 139,
   "height": 58,
   "angle": 0,
   "strokeColor": "#c92a2a",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "dashed",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1009,
   "version": 1,
   "versionNonce": 2009,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     139,
     -58
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-data",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-play",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-data-diag",
   "type": "arrow",
   "x": 646,
   "y": 520,
   "width": 128,
   "height": 0,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1010,
   "version": 1,
   "versionNonce": 2010,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     128,
     0
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-data",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-diag",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-diag-ai",
   "type": "arrow",
   "x": 780,
   "y": 474,
   "width": 139,
   "height": 58,
   "angle": 0,
   "strokeColor": "#c92a2a",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "dashed",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1011,
   "version": 1,
   "versionNonce": 2011,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     -139,
     -58
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-diag",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-ai",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-data-feed",
   "type": "arrow",
   "x": 444,
   "y": 566,
   "width": 128,
   "height": 68,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1012,
   "version": 1,
   "versionNonce": 2012,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     -128,
     68
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-data",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-feed",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-data-policy",
   "type": "arrow",
   "x": 634,
   "y": 566,
   "width": 153,
   "height": 68,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1013,
   "version": 1,
   "versionNonce": 2013,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     153,
     68
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-data",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-policy",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-diag-feed",
   "type": "arrow",
   "x": 774,
   "y": 548,
   "width": 428,
   "height": 104,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1014,
   "version": 1,
   "versionNonce": 2014,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     -428,
     104
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-diag",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-feed",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-diag-policy",
   "type": "arrow",
   "x": 890,
   "y": 566,
   "width": 0,
   "height": 68,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1015,
   "version": 1,
   "versionNonce": 2015,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     0,
     68
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-diag",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-policy",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  },
  {
   "id": "arrow-feed-model",
   "type": "arrow",
   "x": 230,
   "y": 726,
   "width": 0,
   "height": 58,
   "angle": 0,
   "strokeColor": "#495057",
   "backgroundColor": "transparent",
   "fillStyle": "solid",
   "strokeWidth": 2,
   "strokeStyle": "solid",
   "roughness": 0,
   "opacity": 100,
   "groupIds": [],
   "frameId": null,
   "roundness": null,
   "seed": 1016,
   "version": 1,
   "versionNonce": 2016,
   "isDeleted": false,
   "boundElements": [],
   "updated": 1766592000000,
   "link": null,
   "locked": false,
   "points": [
    [
     0,
     0
    ],
    [
     0,
     58
    ]
   ],
   "lastCommittedPoint": null,
   "startBinding": {
    "elementId": "rect-feed",
    "focus": 0,
    "gap": 6
   },
   "endBinding": {
    "elementId": "rect-model",
    "focus": 0,
    "gap": 6
   },
   "startArrowhead": null,
   "endArrowhead": "arrow"
  }
 ],
 "appState": {
  "viewBackgroundColor": "#ffffff",
  "gridSize": null
 },
 "files": {}
}
```
%%
