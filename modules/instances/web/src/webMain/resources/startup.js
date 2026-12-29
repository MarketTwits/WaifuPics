function showStartupError() {
  const panel = document.getElementById("startup");
  if (!panel) return;
  panel.querySelector("progress").hidden = true;
  panel.querySelector("small").hidden = false;
  panel.querySelector("button").hidden = false;
}

// An empty WasmGC struct type. Unsupported engines start JS without downloading Wasm.
function supportsGc() {
  try {
    return WebAssembly.validate(Uint8Array.of(0,97,115,109,1,0,0,0,1,3,1,95,0));
  } catch { return false; }
}

const pageUrl = new URL(location.href);
const installedWorker = navigator.serviceWorker?.controller?.scriptURL;
const offlineJs = !navigator.onLine && installedWorker && !new URL(installedWorker).searchParams.has("wasm");
const preferWasm = !!window.WAIFUPICS_WASM_ENTRY && pageUrl.searchParams.get("runtime") !== "js"
  && !offlineJs && supportsGc();

function startupFailed() {
  if (!document.getElementById("startup")) return;
  if (!preferWasm) return showStartupError();
  // A clean JS runtime avoids partially initialized Compose and a second canvas.
  pageUrl.searchParams.set("runtime", "js");
  location.replace(pageUrl);
}
function wasmFailure(event) {
  if (preferWasm && (event.reason instanceof WebAssembly.CompileError ||
      event.reason instanceof WebAssembly.LinkError)) startupFailed();
}

const startupTimeout = setTimeout(startupFailed, 45000);
window.addEventListener("unhandledrejection", wasmFailure);
window.addEventListener("waifu-ready", () => {
  clearTimeout(startupTimeout);
  window.removeEventListener("unhandledrejection", wasmFailure);
  document.getElementById("startup")?.remove();
  performance.mark("waifu-ready");
  if (window.WAIFUPICS_OFFLINE && "serviceWorker" in navigator) registerUpdates();
}, { once:true });

const application = document.createElement("script");
application.src = preferWasm ? window.WAIFUPICS_WASM_ENTRY : window.WAIFUPICS_ENTRY || "./composeApp.js";
application.onerror = startupFailed;
document.body.appendChild(application);

let workerRegistration, updateStatus, restarting = false;
function publish(status) {
  updateStatus = status;
  window.dispatchEvent(new Event("waifu-" + status));
}
window.addEventListener("waifu-listen", () => {
  if (updateStatus) publish(updateStatus);
});

function watchInstall(worker) {
  if (!worker) return;
  const changed = () => {
    if (worker.state === "installed" && navigator.serviceWorker.controller) publish("available");
    if (worker.state === "redundant" && updateStatus === "checking") publish("failed");
  };
  worker.addEventListener("statechange", changed);
  changed();
}

async function registerUpdates() {
  const service = navigator.serviceWorker;
  let controlled = !!service.controller;
  service.addEventListener("controllerchange", () => {
    // A restart in another tab must never destroy this tab's current selection.
    if (restarting) return location.reload();
    if (controlled) publish("available");
    controlled = true;
  });
  try {
    workerRegistration = await service.register(preferWasm ? "./sw.js?wasm" : "./sw.js",
      { updateViaCache: "none" });
    const registration = workerRegistration;
    registration.addEventListener("updatefound", () => watchInstall(registration.installing));
    watchInstall(registration.installing);
    if (registration.waiting && service.controller) publish("available");
  } catch (error) {
    console.warn("Offline launch unavailable", error);
  }
}

window.addEventListener("waifu-check", async () => {
  const registration = workerRegistration;
  if (!registration || !navigator.onLine) return publish("failed");
  publish("checking");
  try {
    await registration.update();
    if (registration.waiting) publish("available");
    else if (!registration.installing && updateStatus === "checking") publish("current");
  } catch {
    publish("failed");
  }
});

window.addEventListener("waifu-restart", () => {
  if (restarting) return;
  if (!workerRegistration?.waiting) return location.reload();
  restarting = true;
  publish("restarting");
  workerRegistration.waiting.postMessage({ type: "ACTIVATE_UPDATE" });
  setTimeout(() => {
    restarting = false;
    publish("failed");
  }, 12000);
});
