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
form.addEventListener("submit", connectBroker);
locateButton.addEventListener("click", requestLocation);
disconnectButton.addEventListener("click", disconnect);
window.addEventListener("pagehide", disconnect);
if ("serviceWorker" in navigator) window.addEventListener("load", () => navigator.serviceWorker.register("./sw.js").catch(() => {}));
