/*
 * ESP32 BLE Remote Button for Human Activity VS2
 * --------------------------------------------
 * Wiring (Button Pull-Down on GPIO5):
 *   - Push Button pin 1 -> ESP32 GPIO5
 *   - Push Button pin 2 -> ESP32 3V3 (3.3V)
 *   - Internal pull-down enabled via INPUT_PULLDOWN (idle = LOW, pressed = HIGH).
 *   - Note: Avoid holding the button down while powering on/resetting ESP32
 *     because GPIO5 is a boot strapping pin.
 *
 * BLE Protocol (Nordic UART Service):
 *   - Device Name : ESP32-Remote
 *   - Service UUID: 6E400001-B5A3-F393-E0A9-E50E24DCCA9E
 *   - RX UUID     : 6E400002-B5A3-F393-E0A9-E50E24DCCA9E (Write)
 *   - TX UUID     : 6E400003-B5A3-F393-E0A9-E50E24DCCA9E (Notify)
 *   - Payload sent on each press: "REMOTE:NEXT,<count>$"
 */

#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>

#define BUTTON_PIN         5
#define DEVICE_NAME        "ESP32-Remote"
#define SERVICE_UUID       "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHAR_RX_UUID       "6E400002-B5A3-F393-E0A9-E50E24DCCA9E"
#define CHAR_TX_UUID       "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"

#define DEBOUNCE_MS        50UL
#define PRESS_COOLDOWN_MS  350UL

BLEServer *pServer = nullptr;
BLECharacteristic *pTxCharacteristic = nullptr;

volatile bool deviceConnected = false;
bool prevConnected = false;

int lastRawReading = LOW;
int stableState = LOW;
unsigned long lastDebounceMs = 0;
unsigned long lastTriggerMs = 0;
unsigned long pressCount = 0;

class RemoteServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer *server) override {
    deviceConnected = true;
    Serial.println("[BLE] Phone connected");
#ifdef LED_BUILTIN
    digitalWrite(LED_BUILTIN, HIGH);
#endif
  }

  void onDisconnect(BLEServer *server) override {
    deviceConnected = false;
    Serial.println("[BLE] Phone disconnected");
#ifdef LED_BUILTIN
    digitalWrite(LED_BUILTIN, LOW);
#endif
  }
};

void sendNextEvent() {
  pressCount++;
  char payload[40];
  int len = snprintf(payload, sizeof(payload), "REMOTE:NEXT,%lu$", pressCount);
  if (len <= 0) return;

  if (deviceConnected && pTxCharacteristic != nullptr) {
    pTxCharacteristic->setValue(reinterpret_cast<uint8_t *>(payload), static_cast<size_t>(len));
    pTxCharacteristic->notify();
    Serial.print("[TX] ");
    Serial.println(payload);
  } else {
    Serial.print("[WARN] Button pressed while BLE not connected: ");
    Serial.println(payload);
  }

#ifdef LED_BUILTIN
  digitalWrite(LED_BUILTIN, LOW);
  delay(40);
  digitalWrite(LED_BUILTIN, deviceConnected ? HIGH : LOW);
#endif
}

void setup() {
  Serial.begin(115200);
  delay(200);

  pinMode(BUTTON_PIN, INPUT_PULLDOWN);
#ifdef LED_BUILTIN
  pinMode(LED_BUILTIN, OUTPUT);
  digitalWrite(LED_BUILTIN, LOW);
#endif

  BLEDevice::init(DEVICE_NAME);
  pServer = BLEDevice::createServer();
  pServer->setCallbacks(new RemoteServerCallbacks());

  BLEService *pService = pServer->createService(SERVICE_UUID);
  pTxCharacteristic = pService->createCharacteristic(
      CHAR_TX_UUID,
      BLECharacteristic::PROPERTY_NOTIFY
  );
  pTxCharacteristic->addDescriptor(new BLE2902());

  BLECharacteristic *pRxCharacteristic = pService->createCharacteristic(
      CHAR_RX_UUID,
      BLECharacteristic::PROPERTY_WRITE | BLECharacteristic::PROPERTY_WRITE_NR
  );
  (void)pRxCharacteristic;

  pService->start();

  BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(SERVICE_UUID);
  pAdvertising->setScanResponse(true);
  pAdvertising->setMinPreferred(0x06);
  pAdvertising->setMaxPreferred(0x12);
  BLEDevice::startAdvertising();

  Serial.println("[READY] ESP32-Remote BLE advertising started (GPIO5 INPUT_PULLDOWN)");
}

void loop() {
  // Restart BLE advertising after disconnect so phone can reconnect anytime
  if (!deviceConnected && prevConnected) {
    delay(200);
    pServer->startAdvertising();
    Serial.println("[BLE] Advertising restarted");
  }
  prevConnected = deviceConnected;

  // Read GPIO5 button with pull-down logic (LOW = released, HIGH = pressed to 3V3)
  int reading = digitalRead(BUTTON_PIN);
  unsigned long nowMs = millis();

  if (reading != lastRawReading) {
    lastDebounceMs = nowMs;
    lastRawReading = reading;
  }

  if ((nowMs - lastDebounceMs) >= DEBOUNCE_MS) {
    if (reading != stableState) {
      stableState = reading;
      if (stableState == HIGH && (nowMs - lastTriggerMs) >= PRESS_COOLDOWN_MS) {
        lastTriggerMs = nowMs;
        sendNextEvent();
      }
    }
  }

  delay(5);
}
