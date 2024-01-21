#include <Adafruit_NeoPixel.h>

#define NUM_PIXELS 1

Adafruit_NeoPixel pixel(NUM_PIXELS, PIN_NEOPIXEL, NEO_GRB  + NEO_KHZ800);

void setup() {
  // put your setup code here, to run once:
  Serial.begin(115200);
  pixel.begin();
  pixel.setBrightness(50);

}

uint8_t battery=100, value=255;
uint16_t hue = 21846;

void calculate_color(uint8_t battery, uint16_t* hue, uint8_t* value) {
  if(battery > 80){
    *hue = 21846;
    *value = 255;
    return;
  }
  *hue = ((battery-10)* 21846)/80; // HSV: 655356/3 == GREEN
  *value = 255;
  if(battery <= 10) {
    *hue = 0;
    *value = 255 - (10-battery)*20;
  }
}

void flicker(uint16_t* hue, uint8_t* value) {
  int flicker = random(0, 55);
  *hue -= flicker * 86;
  if (*hue >21846) *hue = 0; //unsigned underflow repair
  if(*value ==255)
    *value -= flicker;
}

void loop() {
  // put your main code here, to run repeatedly:
  
  //red flame
  //int r = 226, g= 121, b = 35;
  //green flame
  calculate_color(battery, &hue, &value);
  flicker(&hue, &value);
  uint32_t rgb_color = pixel.ColorHSV(hue, 255, value);
  pixel.setPixelColor(0, rgb_color);
  pixel.show();
  delay(random(13,128));
  if (battery > 0) --battery;
  else battery = 100;
}
