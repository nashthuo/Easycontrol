package top.saymzx.easycontrol.app.entity;

public class Device {
  public Integer id;
  public String name;
  public String address;
  public String fallbackAddress;
  public boolean isAudio;
  public Integer maxSize;
  public Integer maxFps;
  public Integer maxVideoBit;
  public boolean setResolution;
  public String appPackage = "";
  // ro.serialno of the phone, saved at the first good connection (never logged).
  public String serial = "";
  // The last address that connected to this phone.
  public String lastAddress = "";
  // The Wi-Fi gateway of the network at the last good connection ("" = none). Address 4 and the
  // subnet scan are used only while the tablet is on that same network.
  public String lastGateway = "";

  public Device(Integer id, String name, String address, String fallbackAddress, boolean isAudio,
                Integer maxSize, Integer maxFps, Integer maxVideoBit, boolean setResolution) {
    this.id = id;
    this.name = name;
    this.address = address;
    this.fallbackAddress = fallbackAddress;
    this.isAudio = isAudio;
    this.maxSize = maxSize;
    this.maxFps = maxFps;
    this.maxVideoBit = maxVideoBit;
    this.setResolution = setResolution;
  }

  public static Device getDefaultDevice() {
    Setting setting = AppData.setting;
    return new Device(null, "", "", "", setting.getDefaultIsAudio(), setting.getDefaultMaxSize(),
      setting.getDefaultMaxFps(), setting.getDefaultVideoBit(), setting.getDefaultSetResolution());
  }

  public static boolean isValidAppPackage(String name) {
    return name.isEmpty() || name.matches("[A-Za-z0-9._]{1,200}");
  }
}
