const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");

// Exercise the actual card back script without DOM/npm dependencies. In
// particular, correct prefixes plus gray (typeMissed) suffixes must be wrong.
const html = fs.readFileSync("card-retry-v2/back.html", "utf8");
const match = html.match(/<script>\s*(\(function \(\) \{[\s\S]*?\}\)\(\);)\s*<\/script>/);
assert.ok(match, "Card back retry script must exist");

async function runCase(classes, reps) {
    const activeClasses = new Set(classes);
    let marker = null;
    let timer = null;
    let result = null;
    const doc = {
        querySelector(selector) {
            return activeClasses.has(selector.slice(1)) ? {} : null;
        },
        getElementById(id) {
            return marker && marker.id === id ? marker : null;
        },
        createElement() {
            return { id: "", textContent: "", remove() { marker = null; } };
        },
        body: { appendChild(element) { marker = element; } }
    };
    const sandbox = {
        document: doc,
        MutationObserver: class {
            observe() {}
            disconnect() {}
        },
        setTimeout(callback) { timer = callback; return 1; },
        clearTimeout() {},
        console,
        AnkiDroidJS: {
            init() {
                return {
                    ankiGetCardReps: async () => ({ value: reps }),
                    ankiSetTypeAnswerResult: async (value) => { result = value; }
                };
            }
        }
    };
    vm.runInNewContext(match[1], sandbox);
    assert.ok(timer, "Result evaluation should be scheduled");
    await timer();
    return { result, marker: marker ? marker.textContent : null };
}

(async () => {
    assert.deepEqual(await runCase(["typeGood"], 4),
        { result: "correct", marker: "ANKI_CORRECT" });
    assert.deepEqual(await runCase(["typeGood", "typeMissed"], 4),
        { result: "wrong", marker: "ANKI_WRONG" });
    assert.deepEqual(await runCase(["typeGood", "typeBad"], 4),
        { result: "wrong", marker: "ANKI_WRONG" });
    assert.deepEqual(await runCase(["typeMissed"], 4),
        { result: "wrong", marker: "ANKI_WRONG" });
    assert.deepEqual(await runCase([], 4),
        { result: "wrong", marker: "ANKI_WRONG" });
    assert.deepEqual(await runCase([], 0),
        { result: null, marker: null });
    assert.deepEqual(await runCase(["typeMissed"], 0),
        { result: null, marker: null });
    console.log("Typed retry card-template regression cases passed");
})().catch(error => {
    console.error(error);
    process.exitCode = 1;
});
