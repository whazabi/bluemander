#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>

#include <Adafruit_NeoPixel.h>

BLEServer* pServer = NULL;
BLECharacteristic* pCharacteristic = NULL;
bool deviceConnected = false;
bool oldDeviceConnected = false;
uint8_t colorValue = 255;
uint16_t hue = 21846; //HSV: 65536/3 = GREEN

// See the following for generating UUIDs:
// https://www.uuidgenerator.net/

#define BLUEMANDER_UUID     "9941cd5a-b881-11ee-a506-0242ac120002"
#define BATTERY_UUID "a6340ff0-b881-11ee-a506-0242ac120002"

#define NUM_PIXELS 1
#define PIN_FLAME 4 //QTPY_ESP32C3 A0; XIAO_ESP32S3 D3

Adafruit_NeoPixel* pFlamePixel = new Adafruit_NeoPixel(NUM_PIXELS, PIN_FLAME, NEO_GRB + NEO_KHZ800);
Adafruit_NeoPixel* pOnboardPixel = new Adafruit_NeoPixel(NUM_PIXELS, PIN_NEOPIXEL, NEO_GRB + NEO_KHZ800);


class MyServerCallbacks: public BLEServerCallbacks {
    void onConnect(BLEServer* pServer) {
      deviceConnected = true;
      BLEDevice::startAdvertising();
    };

    void onDisconnect(BLEServer* pServer) {
      deviceConnected = false;
    }
};

void calculateColor(uint8_t* battery, uint16_t* hue, uint8_t* colorValue) {
  if (*battery > 80) {
    *hue = 24000;
    *colorValue = 255;
    return;
  }
  *hue = (*battery * 21846)/80;
  *colorValue = 255;
  if (*battery <= 15) {
    *hue = 0;
    *colorValue = 255 - (15-*battery)*20;
  }
}

class BatteryCallback : public BLECharacteristicCallbacks {
  void onWrite(BLECharacteristic* pCharacteristic) {
    uint8_t* battery = pCharacteristic->getData();
    if (pCharacteristic->getLength() > 0) {
      Serial.println("*************");
      Serial.print("Battery: ");
      Serial.println(*battery);
      Serial.println("*************");
      calculateColor(battery, &hue, &colorValue);
    }
  }
};

void flicker(uint16_t* hue, uint8_t* colorValue) {
  uint8_t maxFlicker = min<uint8_t>(*colorValue, 55);
  uint8_t flicker = random(0, maxFlicker);
  if (*hue > 21846) *hue -= flicker * 43;
  else *hue -= flicker * 86;
  if (*hue > 24000) *hue = 0; //unsigned int underflow repair 22000 = max green
  *colorValue -= flicker;
}



void setup() {
  Serial.begin(115200);

  /***************************************************************/
  //setup BLE Server
  /***************************************************************/
  // Create the BLE Device
  BLEDevice::init("Bluemander");

  // Create the BLE Server
  pServer = BLEDevice::createServer();
  pServer->setCallbacks(new MyServerCallbacks());

  // Create the BLE Service
  BLEService *pBluemanderService = pServer->createService(BLUEMANDER_UUID);

  // Create a BLE Characteristic
  BLECharacteristic* pBatteryCharacteristic = pBluemanderService->createCharacteristic(
                      BATTERY_UUID,
                      BLECharacteristic::PROPERTY_READ   |
                      BLECharacteristic::PROPERTY_WRITE
                    );

  // https://www.bluetooth.com/specifications/gatt/viewer?attributeXmlFile=org.bluetooth.descriptor.gatt.client_characteristic_configuration.xml
  // Create a BLE Descriptor
  pBatteryCharacteristic->addDescriptor(new BLE2902());
  pBatteryCharacteristic->setCallbacks(new BatteryCallback());
  //pBatteryCharacteristic->setValue(5);

  // Start the service
  pBluemanderService->start();

  // Start advertising
  BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
  pAdvertising->addServiceUUID(BLUEMANDER_UUID);
  pAdvertising->setScanResponse(false);
  pAdvertising->setMinPreferred(0x0);  // set value to 0x00 to not advertise this parameter
  BLEDevice::startAdvertising();
  Serial.println("Waiting a client connection to notify...");
  
  /***************************************************************/
  //setup NeoPixel
  /***************************************************************/
  pFlamePixel->begin();
  pFlamePixel->setBrightness(200);
  pOnboardPixel->begin();
  pOnboardPixel->setBrightness(80);
}

void loop() {
    // notify changed value
    if (deviceConnected) {
/*        pCharacteristic->setValue((uint8_t*)&value, 4);
        pCharacteristic->notify();
        value++;
*/    uint16_t tempHue = hue;
      uint8_t tempValue = colorValue;
      flicker(&tempHue, &tempValue);
      uint32_t rgbColor = pFlamePixel->ColorHSV(tempHue, 255, tempValue);
      pFlamePixel->setPixelColor(0, rgbColor);
      pFlamePixel->show();
      pOnboardPixel->setPixelColor(0, rgbColor);
      pOnboardPixel->show();
      delay(random(13, 128)); // bluetooth stack will go into congestion, if too many packets are sent, in 6 hours test i was able to go as low as 3ms
    }
    // disconnecting
    else if (!deviceConnected && oldDeviceConnected) {
        delay(500); // give the bluetooth stack the chance to get things ready
        pServer->startAdvertising(); // restart advertising
        Serial.println("start advertising");
        oldDeviceConnected = deviceConnected;
        pFlamePixel->setPixelColor(0, 255, 255, 255);
        pFlamePixel->show();
        pOnboardPixel->setPixelColor(0, 255, 255, 255);
        pOnboardPixel->show();
        delay(500);
        pFlamePixel->setPixelColor(0, 0, 0, 0);
        pOnboardPixel->setPixelColor(0, 0, 0, 0);
        pFlamePixel->show();
        pOnboardPixel->show();
        delay(500);
    }
    // connecting
    else if (deviceConnected && !oldDeviceConnected) {
        // do stuff here on connecting
        oldDeviceConnected = deviceConnected;
    }
    else {
        pFlamePixel->setPixelColor(0, 255, 255, 255);
        pFlamePixel->show();
        pOnboardPixel->setPixelColor(0, 255, 255, 255);
        pOnboardPixel->show();
        delay(500);
        pFlamePixel->setPixelColor(0, 0, 0, 0);
        pOnboardPixel->setPixelColor(0, 0, 0, 0);
        pFlamePixel->show();
        pOnboardPixel->show();
        delay(500);
    }
}
