import mqtt from "mqtt";
import maplibregl from "maplibre-gl";
import "maplibre-gl/dist/maplibre-gl.css";
import "./style.css";

const byId = (id) => document.getElementById(id);
const form = byId("connection-form");
const connectButton = form.querySelector('button[type="submit"]');
const locateButton = byId("locate-button");
const disconnectButton = byId("disconnect-button");
const pill = byId("connection-pill");
const requestMessage = byId("request-message");
let client = null;
let vehicleId = "";
let pendingRequest = null;
let map = null;
let marker = null;

function setConnectionState(connected, label) {
  pill.textContent = label;
  pill.classList.toggle("online", connected);
  pill.classList.toggle("offline", !connected);
  locateButton.disabled = !connected;
  disconnectButton.disabled = !connected;
  connectButton.disabled = connected;
}
function setRequestMessage(message) { requestMessage.textContent = message; }
function stopPendingRequest() {
  if (pendingRequest?.timer) window.clearTimeout(pendingRequest.timer);
  pendingRequest = null;
}
function showLocation(payload) {
  const latitude = Number(payload.latitude);
  const longitude = Number(payload.longitude);
  const accuracy = Number(payload.accuracyMeters);
  const fixDate = new Date(payload.fixTime);
  if (!Number.isFinite(latitude) || !Number.isFinite(longitude) || latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
    setRequestMessage("Сервер прислал некорректные координаты."); return;
  }
  byId("coordinates").textContent = `${latitude.toFixed(6)}, ${longitude.toFixed(6)}`;
  byId("accuracy").textContent = `Точность: ${Number.isFinite(accuracy) ? Math.round(accuracy) + " м" : "неизвестна"} · Источник: ${payload.provider || "неизвестен"}`;
  byId("position-state").textContent = "Последняя полученная позиция";
  byId("position-time").textContent = Number.isNaN(fixDate.getTime()) ? "Время неизвестно" : fixDate.toLocaleString();
  setRequestMessage("Координаты получены. GPS-запрос на магнитоле завершён.");
  if (map) {
    const point = [longitude, latitude];
    if (!marker) marker = new maplibregl.Marker({ color: "#ff4545" }).setLngLat(point).addTo(map);
    else marker.setLngLat(point);
    map.flyTo({ center: point, zoom: 15, essential: true });
  }
}
function configureMap(styleUrl) {
  if (!styleUrl) return;
  if (!styleUrl.startsWith("https://")) { setRequestMessage("Стиль карты должен быть доступен по HTTPS."); return; }
  if (map) map.remove();
  byId("map-placeholder").hidden = true;
  map = new maplibregl.Map({ container: "map", style: styleUrl, center: [0, 0], zoom: 1, attributionControl: true });
  map.addControl(new maplibregl.NavigationControl(), "top-right");
  map.on("error", () => {
    byId("map-placeholder").hidden = false;
    byId("map-placeholder").querySelector("strong").textContent = "КАРТА НЕДОСТУПНА";
  });
}
function connectBroker(event) {
  event.preventDefault();
  if (client) client.end(true);
  const url = byId("broker-url").value.trim();
  vehicleId = byId("vehicle-id").value.trim();
  const username = byId("mqtt-username").value.trim();
  const password = byId("mqtt-password").value;
  const styleUrl = byId("map-style").value.trim();
  if (!url.startsWith("wss://")) { setRequestMessage("Для защиты учётных данных адрес должен начинаться с wss://"); return; }
  if (!vehicleId || !username || !password) { setRequestMessage("Заполните ID автомобиля, логин и пароль."); return; }
  connectButton.disabled = true;
  setConnectionState(false, "ПОДКЛЮЧЕНИЕ…");
  setRequestMessage("Подключаемся к защищённому MQTT-брокеру…");
  client = mqtt.connect(url, { username, password, clientId: `ctkz-owner-${crypto.randomUUID()}`, clean: true, connectTimeout: 10000, reconnectPeriod: 0, protocolVersion: 4 });
  client.on("connect", () => {
    client.subscribe([`vehicles/${vehicleId}/telemetry`, `vehicles/${vehicleId}/status`], { qos: 1 }, (error) => {
      if (error) {
        setConnectionState(false, "ОШИБКА ПОДПИСКИ");
        setRequestMessage("Брокер отклонил подписку. Проверьте ACL для этого автомобиля.");
        client.end(true); return;
      }
      setConnectionState(true, "НА СВЯЗИ");
      setRequestMessage("Связь установлена. GPS на магнитоле пока не запрашивается.");
      configureMap(styleUrl);
    });
  });
  client.on("message", (topic, bytes) => {
    let payload;
    try { payload = JSON.parse(bytes.toString()); } catch { return; }
    if (topic.endsWith("/status")) {
      byId("position-state").textContent = payload.online === false ? "Магнитола не в сети" : "Связь с магнитолой активна";
      return;
    }
    if (topic.endsWith("/telemetry") && (payload.type === "location" || payload.type === "error")) {
      if (!pendingRequest || payload.requestId !== pendingRequest.id) return;
      stopPendingRequest();
      if (payload.type === "location") showLocation(payload);
      else setRequestMessage(payload.message || "Магнитола не смогла получить координаты.");
    }
  });
  client.on("error", () => {
    setConnectionState(false, "ОШИБКА СВЯЗИ");
    setRequestMessage("Не удалось подключиться. Проверьте адрес, TLS, логин, пароль и ACL.");
  });
  client.on("close", () => {
    stopPendingRequest(); setConnectionState(false, "НЕ ПОДКЛЮЧЕНО");
  });
}
function requestLocation() {
  if (!client?.connected || pendingRequest) return;
  const now = Math.floor(Date.now() / 1000);
  const id = crypto.randomUUID();
  const command = { type: "locate", requestId: id, issuedAt: now, expiresAt: now + 30 };
  pendingRequest = { id, timer: window.setTimeout(() => {
    pendingRequest = null;
    setRequestMessage("Время ожидания истекло. Магнитола могла быть офлайн или GPS не получил фикс.");
  }, 30000) };
  setRequestMessage("Запрос отправлен. Ждём ответ магнитолы…");
  client.publish(`vehicles/${vehicleId}/commands`, JSON.stringify(command), { qos: 1, retain: false }, (error) => {
    if (error) { stopPendingRequest(); setRequestMessage("Не удалось отправить команду. Проверьте разрешения MQTT."); }
  });
}
function disconnect() {
  stopPendingRequest();
  if (client) client.end(true);
  client = null; vehicleId = "";
  setConnectionState(false, "НЕ ПОДКЛЮЧЕНО");
  setRequestMessage("Подключение закрыто. Учётные данные удалены из памяти вкладки.");
}

const pairingVideo = byId("pairing-video");
const pairingStatus = byId("pairing-status");
let cameraStream = null;
let scannerActive = false;
let ownerPairing = false;
let ownerPairingContext = null;

function stopQrScanner() {
  scannerActive = false;
  if (cameraStream) cameraStream.getTracks().forEach((track) => track.stop());
  cameraStream = null;
  pairingVideo.srcObject = null;
  pairingVideo.hidden = true;
  byId("scan-start").disabled = false;
  byId("scan-stop").disabled = true;
}
async function scanQr() {
  if (!("BarcodeDetector" in window) || !navigator.mediaDevices?.getUserMedia) {
    pairingStatus.textContent = "Автосканирование недоступно в этом браузере. Вставьте текст QR-кода вручную.";
    return;
  }
  try {
    const detector = new BarcodeDetector({ formats: ["qr_code"] });
    cameraStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: "environment" } }, audio: false });
    pairingVideo.srcObject = cameraStream;
    pairingVideo.hidden = false;
    await pairingVideo.play();
    scannerActive = true;
    byId("scan-start").disabled = true;
    byId("scan-stop").disabled = false;
    pairingStatus.textContent = "Наведите камеру на QR-код магнитолы.";
    const scanFrame = async () => {
      if (!scannerActive) return;
      try {
        const codes = await detector.detect(pairingVideo);
        if (codes.length && codes[0].rawValue) {
          byId("pairing-payload").value = codes[0].rawValue;
          stopQrScanner();
          pairingStatus.textContent = "QR считан. Нажмите «Привязать этот телефон».";
          return;
        }
      } catch { /* Continue scanning; camera frames can be temporarily unavailable. */ }
      if (scannerActive) requestAnimationFrame(scanFrame);
    };
    requestAnimationFrame(scanFrame);
  } catch {
    stopQrScanner();
    pairingStatus.textContent = "Не удалось открыть камеру. Разрешите доступ или вставьте QR-код вручную.";
  }
}
function parsePairingPayload(raw) {
  const value = JSON.parse(raw);
  if (value.protocol !== "ctkz-pair-v1" || typeof value.sessionId !== "string" ||
      typeof value.token !== "string" || typeof value.enrollmentUrl !== "string" ||
      !value.enrollmentUrl.startsWith("https://")) throw new Error("Неверный формат QR-кода.");
  return value;
}
async function ownerPair() {
  if (ownerPairing) return;
  let payload;
  try { payload = parsePairingPayload(byId("pairing-payload").value.trim()); }
  catch (error) { pairingStatus.textContent = error.message || "Не удалось прочитать QR."; return; }
  ownerPairing = true;
  byId("pairing-submit").disabled = true;
  pairingStatus.textContent = "Отправляем запрос владельца. Подтвердите его на магнитоле…";
  try {
    const claim = await fetch(payload.enrollmentUrl, {
      method: "POST", headers: { "Content-Type": "application/json", "Accept": "application/json" },
      body: JSON.stringify({ token: payload.token, owner_label: "Владелец телефона" })
    });
    if (!claim.ok) throw new Error(claim.status === 409 ? "QR уже использован или недействителен." : "Сервер отклонил запрос привязки.");
    pairingStatus.textContent = "Запрос отправлен. Ожидаем подтверждение на магнитоле…";
    const credentialUrl = payload.enrollmentUrl.replace(/\/claim$/, "/credential");
    ownerPairingContext = { revokeUrl: payload.enrollmentUrl.replace(/\/claim$/, "/revoke"), token: payload.token };
    const deadline = Date.now() + 5 * 60 * 1000;
    while (Date.now() < deadline) {
      await new Promise((resolve) => window.setTimeout(resolve, 2500));
      const response = await fetch(credentialUrl, {
        method: "POST", headers: { "Content-Type": "application/json", "Accept": "application/json" },
        body: JSON.stringify({ token: payload.token })
      });
      if (response.ok) {
        const credential = await response.json();
        if (credential.role !== "owner" || !credential.brokerUsername || !credential.brokerPassword) throw new Error("Сервер вернул неполные учётные данные.");
        byId("vehicle-id").value = credential.vehicleId;
        byId("mqtt-username").value = credential.brokerUsername;
        byId("mqtt-password").value = credential.brokerPassword;
        pairingStatus.textContent = "Телефон привязан. Данные находятся только в памяти вкладки. Укажите WSS-адрес брокера и нажмите «Подключиться».";
        byId("pairing-revoke").hidden = false;
        return;
      }
      if (response.status !== 409) throw new Error("Не удалось получить учётные данные владельца.");
    }
    throw new Error("Время ожидания истекло. Создайте новую QR-сессию.");
  } catch (error) {
    pairingStatus.textContent = error.message || "Ошибка привязки. Попробуйте создать новую сессию.";
  } finally {
    ownerPairing = false;
    byId("pairing-submit").disabled = false;
  }
}

async function revokeOwnerAccess() {
  if (!ownerPairingContext || !window.confirm("Отозвать MQTT-доступ этого владельца?")) return;
  const button = byId("pairing-revoke");
  button.disabled = true;
  try {
    const response = await fetch(ownerPairingContext.revokeUrl, {
      method: "POST", headers: { "Content-Type": "application/json", "Accept": "application/json" },
      body: JSON.stringify({ token: ownerPairingContext.token })
    });
    if (!response.ok) throw new Error("Сервер не подтвердил отзыв доступа.");
    if (client) disconnect();
    byId("mqtt-username").value = "";
    byId("mqtt-password").value = "";
    ownerPairingContext = null;
    button.hidden = true;
    pairingStatus.textContent = "Доступ владельца отозван на сервере. Старые MQTT-учётные данные больше не должны работать.";
  } catch (error) {
    pairingStatus.textContent = error.message || "Не удалось отозвать доступ.";
  } finally {
    button.disabled = false;
  }
}
byId("pairing-revoke").addEventListener("click", revokeOwnerAccess);

byId("scan-start").addEventListener("click", scanQr);
byId("scan-stop").addEventListener("click", stopQrScanner);
byId("pairing-submit").addEventListener("click", ownerPair);

form.addEventListener("submit", connectBroker);
locateButton.addEventListener("click", requestLocation);
disconnectButton.addEventListener("click", disconnect);
window.addEventListener("pagehide", disconnect);
if ("serviceWorker" in navigator) window.addEventListener("load", () => navigator.serviceWorker.register("./sw.js").catch(() => {}));
