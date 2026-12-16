// Start with the signed-in test AVD on Create videos > All. Never submit a prompt.
import assert from "node:assert/strict";
import { clone, makeADB, pause } from "./support.mjs";

const [serial, avd, sdk] = process.argv.slice(2);
assert.ok(serial && avd && sdk, "Usage: node test-video-groups.mjs emulator-PORT AVD_NAME SDK");
const adb = makeADB({ serial, adb: process.env.ADB || "adb" }, avd, sdk);
const all = ["All", "すべて"];
const style = ["Style", "スタイル"];

function readPicker() {
  const dump = adb("exec-out", "uiautomator", "dump", "/dev/tty");
  assert.equal(dump.status, 0, "UI dump failed");
  const nodes = Array.from(dump.stdout.matchAll(/<node\b[^>]*>/g), ([tag]) =>
    Object.fromEntries(Array.from(tag.matchAll(/([\w-]+)="([^"]*)"/g), ([, key, value]) => [key, value]))
  ).filter(n => n.package === clone);
  const cards = nodes.filter(n => n["resource-id"]?.endsWith(":id/assistant_robin_rich_content_template_image_view")
    && n["content-desc"]);
  assert.ok(cards.length, "No templates visible. Open Create videos first.");
  const first = cards[0]["content-desc"];
  const ratio = nodes.some(n => /aspect ratio|縦横比|アスペクト比/i.test(n.text + " " + n["content-desc"]));
  // Never persist the hierarchy, account details or template labels.
  return { nodes, first, ratio };
}

function tapTab(state, labels) {
  const matches = state.nodes.filter(n => labels.includes(n.text) && n.enabled === "true" &&
    n.class === "android.widget.TextView");
  assert.equal(matches.length, 1, "Expected one visible category label");
  const coords = matches[0].bounds.match(/^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$/);
  assert.ok(coords, "Invalid category bounds");
  const [x, y, right, bottom] = coords.slice(1).map(Number);
  assert.ok(right > x && bottom > y, "Category outside viewport");
  const result = adb("shell", "input", "tap", String((x + right) >> 1), String((y + bottom) >> 1));
  assert.equal(result.status, 0, "Category tap failed");
}

const initial = readPicker();
assert.ok(initial.nodes.some(n => all.includes(n.text)), "All tab missing");
tapTab(initial, style);
await pause(350);
const filtered = readPicker();
tapTab(filtered, all);
await pause(350);
const restored = readPicker();
assert.ok(initial.first === restored.first, "All did not return to the initial card");
assert.ok(initial.first !== filtered.first, "Same first card for both tabs. Check the lists manually.");
console.log("All → Style → All passed. Aspect ratio label visible:", restored.ratio);
