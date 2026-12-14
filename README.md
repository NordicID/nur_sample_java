# NurApi samples for Java

Small console programs that show how to use Nordic ID UHF RFID readers with
[NurApi](https://nordicid.github.io/nur_nurapi_java/), the Java library for readers with a NUR module.
Each sample is one class with comments that explain the steps.

## Run a sample

You need a JDK, version 17 or later, and a reader on USB, on a serial port or in the network. Gradle and the
libraries are downloaded the first time.

```sh
git clone https://github.com/NordicID/nur_sample_java.git
cd nur_sample_java
./gradlew run --console=plain -q -Psample=SimpleInventory
```

In the Windows command prompt, write `gradlew` instead of `./gradlew`. Without `-Psample`, the command shows the
names of all samples.

### Select the reader

Without an argument, a sample uses the reader on USB. Give another one with `--args`:

```sh
./gradlew run --console=plain -q -Psample=SimpleInventory --args="tcp://192.168.1.110"
```

| Reader | Argument |
| --- | --- |
| Network | `tcp://192.168.1.110`, or `tcp://192.168.1.110:4333` with the port. `DeviceSearch` finds the address. |
| USB or serial port on Windows | `COM7` |
| USB or serial port on Linux | `/dev/ttyACM0` for USB, `/dev/ttyS0` for a serial port |

On Linux, your user needs access to the port. On many distributions this command gives it, after you log in again:

```sh
sudo usermod -a -G dialout $USER
```

### Visual Studio Code

1. Open the folder, and install the recommended extensions when Visual Studio Code asks.
2. Open a sample, such as [SimpleInventory.java](src/main/java/com/nordicid/samples/SimpleInventory.java).
3. Press F5. Enter the arguments, or leave them empty for the reader on USB.

Other development environments can open the folder as a Gradle project.

## Samples

Start with `Connection` and `SimpleInventory`. All samples except `DeviceSearch` also take the reader as an
argument. Arguments in brackets can be left out.

| Sample | What it shows | Arguments | Guide |
| --- | --- | --- | --- |
| [Connection](src/main/java/com/nordicid/samples/Connection.java) | Connect, show the reader, connect again after the connection was lost | | [Connecting to a reader](https://nordicid.github.io/nur_nurapi_java/viewer.html#connecting-to-a-reader) |
| [DeviceSearch](src/main/java/com/nordicid/samples/DeviceSearch.java) | Find the readers in the network | | |
| [SimpleInventory](src/main/java/com/nordicid/samples/SimpleInventory.java) | Find the tags in range | | [Running an inventory](https://nordicid.github.io/nur_nurapi_java/viewer.html#running-an-inventory) |
| [InventoryStream](src/main/java/com/nordicid/samples/InventoryStream.java) | Read tags without a break | | [Streaming and filters](https://nordicid.github.io/nur_nurapi_java/viewer.html#streaming-and-filters) |
| [InventorySelect](src/main/java/com/nordicid/samples/InventorySelect.java) | Find only the tags whose EPC has a given start | `E280` | [Filters](https://nordicid.github.io/nur_nurapi_java/viewer.html#filters) |
| [InventoryRead](src/main/java/com/nordicid/samples/InventoryRead.java) | Read tag memory during an inventory | | [Reading data with the inventory](https://nordicid.github.io/nur_nurapi_java/viewer.html#reading-data-with-the-inventory) |
| [ReadTag](src/main/java/com/nordicid/samples/ReadTag.java) | Read the memory of one tag | `[epc]` | [Reading and writing tags](https://nordicid.github.io/nur_nurapi_java/viewer.html#reading-and-writing-tags) |
| [WriteTag](src/main/java/com/nordicid/samples/WriteTag.java) | Write the EPC of one tag | `[epc [newEpc]]` | [Write a new EPC](https://nordicid.github.io/nur_nurapi_java/viewer.html#write-a-new-epc) |
| [Settings](src/main/java/com/nordicid/samples/Settings.java) | Show and change the power and other radio settings | | [Module information and settings](https://nordicid.github.io/nur_nurapi_java/viewer.html#module-information-and-settings) |
| [Diagnostics](src/main/java/com/nordicid/samples/Diagnostics.java) | Show the temperature and the counters of the reader | | |
| [Gpio](src/main/java/com/nordicid/samples/Gpio.java) | Watch inputs and switch outputs | | |
| [FirmwareUpdate](src/main/java/com/nordicid/samples/FirmwareUpdate.java) | Update the firmware of the NUR module | `firmware.bin` | [Updating firmware](https://nordicid.github.io/nur_nurapi_java/viewer.html#updating-firmware) |

Samples that change a setting restore it at the end. Let `Diagnostics` run to its end, and end `Gpio` with the
command `quit`. If you stop them in another way, the changes stay in the reader.

The package [common](src/main/java/com/nordicid/samples/common) has the code that the samples share, such as
selecting and connecting the reader.

## Use NurApi in your own project

Copy the `repositories` and `dependencies` from [build.gradle](build.gradle). You need only the transport for your
kind of reader, and Java 8 or later.

Without Gradle or Maven, download these files and add them to the class path:

- [NurApi.jar](https://github.com/NordicID/nur_sdk/blob/master/java/NurApi.jar)
- For network readers:
  [NurApiTransportTcp.jar](https://github.com/NordicID/nur_sdk/blob/master/java/transports/NurApiTransportTcp.jar)
- For USB and serial ports:
  [NurApiTransportSerial.jar](https://github.com/NordicID/nur_sdk/blob/master/java/transports/NurApiTransportSerial.jar)
  and [jSerialComm](https://repo1.maven.org/maven2/com/fazecast/jSerialComm/), version 2.11.4 or later

## The old samples

The earlier version of this repository, with Eclipse projects and bundled jars, has the tag
[legacy-eclipse](https://github.com/NordicID/nur_sample_java/tree/legacy-eclipse). It is no longer maintained.

| Old | New |
| --- | --- |
| `00_Connection` | `Connection` |
| `01_SimpleInventory` | `SimpleInventory` |
| `02_InventoryStream` | `InventoryStream` |
| `03_InventorySelect` | `InventorySelect` |
| `04_InventoryRead` | `InventoryRead` |
| `05_ReadTag` | `ReadTag` |
| `06_WriteTag` | `WriteTag` |
| `07_Settings` | `Settings` |
| `08_Diagnostics` | `Diagnostics` |
| `09_GPIO` | `Gpio` |
| `10_DevSearch` | `DeviceSearch` |
| `11_ClientConnection` | None. `NurApiSocketServer`, for readers that open the connection themselves, is no longer supported. |
| `FwUpdate` (NiduProg) | Not in this repository any more. `FirmwareUpdate` updates the NUR module from a single file. |
| `transports` | The libraries `nurapi-transport-tcp` and `nurapi-transport-serial`. Their documentation explains [how to move to them](https://nordicid.github.io/nur_nurapi_java/). |

## License

[MIT](LICENSE)
