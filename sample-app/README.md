# Brady Java sample application

A desktop application that shows how to use [NurApi](https://nordicid.github.io/nur_nurapi_java/) in a real program.
It is written in Java with JavaFX. You can use it to try your Brady or Nordic ID UHF RFID reader, and copy its code to
your own application.

If you are new to NurApi, start with the [console samples](../README.md). Each of them shows one thing.

![The window during an inventory, with example tags](docs/inventory.png)

## Run the application

You need a JDK, version 17 or later, and a reader. Run this in the main folder of the repository:

```sh
./gradlew -p sample-app run
```

In the Windows command prompt, write `.\gradlew` instead of `./gradlew`. The first start downloads Gradle and the
libraries, which can take some minutes.

The application searches for readers when it starts. Select **Connect** beside your reader, or type its address:

| Reader | Address |
| --- | --- |
| Network | `tcp://192.168.1.110`, or `tcp://192.168.1.110:4333` with the port |
| USB or serial port | `COM7` on Windows, `/dev/ttyACM0` on Linux, a name that starts with `/dev/cu.` on macOS |
| Bluetooth LE | `ble://00:11:22:33:44:55` |

- Bluetooth LE works only on Windows 11 with an x64 processor. A handheld reader switches itself off after a minute
  without a connection. Press its trigger to switch it on.
- The search finds only the network readers in the same part of the network as your computer. Type the address of
  others.
- On Linux, your user needs access to the port. The [main README](../README.md#select-the-reader) tells how to get it.

To work on the code, open the folder `sample-app` in your development environment as a Gradle project. To start the
application from there, run the class [Launcher](src/main/java/com/nordicid/sampleapp/Launcher.java).

## What it does

| Tab | Functions | Shown for |
| --- | --- | --- |
| Inventory | Reads tags once or without a break, with statistics, filters, and the settings of the reader. Select a tag to read its memory, write its user memory, change its EPC, or measure its signal. | All readers |
| Barcode | Reads barcodes with a button or the trigger | Readers with a barcode reader |
| Distance | Shows the distance to an object, and starts an inventory when one comes near | Readers with a distance sensor |
| Diagnostics | Shows the condition of the reader, switches GPIO outputs, tests the antennas and scans the channels. Restarts the reader, switches it off and sets its keyboard mode. | All readers. Some parts need a reader that has the function. |
| Event log | Lists what has happened | All readers |

The application asks the reader what it has, and shows only that. It does not decide by the model.

Take care with these functions:

- **Writing to a tag** replaces what is in it. Use test tags, and not ones that are attached to goods.
- **Settings** last until the reader restarts. With **Store to flash** they stay also after that.
- **Keyboard mode** is stored in the reader. Switching it on or off restarts the reader, and it can forget the devices
  that it is paired with.
- **GPIO outputs** can control machines. Check what is wired to them before you switch them.

The application does not update the firmware, and it does not lock tags, kill them or write their passwords.

## Find the code that you need

The code is in [src/main/java/com/nordicid/sampleapp](src/main/java/com/nordicid/sampleapp). Only the package `ui` and
`SampleApp` use JavaFX. You can copy the other packages to a program with another user interface.

| Subject | Class |
| --- | --- |
| Connect over the network, USB, a serial port or Bluetooth LE | [ReaderAddress](src/main/java/com/nordicid/sampleapp/reader/ReaderAddress.java), [ReaderSession](src/main/java/com/nordicid/sampleapp/reader/ReaderSession.java) |
| Keep the connection open, and open it again when it is lost | [ReaderSession](src/main/java/com/nordicid/sampleapp/reader/ReaderSession.java) |
| Find readers | [ReaderDiscovery](src/main/java/com/nordicid/sampleapp/reader/ReaderDiscovery.java) |
| Find out what the reader has | [ReaderDetails](src/main/java/com/nordicid/sampleapp/reader/ReaderDetails.java) |
| Read tags without a break, with filters, or with the trigger | [InventoryService](src/main/java/com/nordicid/sampleapp/inventory/InventoryService.java) |
| Collect the tags and count statistics | [InventoryModel](src/main/java/com/nordicid/sampleapp/inventory/InventoryModel.java) |
| Change the power, antennas and other settings | [ReaderSettings](src/main/java/com/nordicid/sampleapp/inventory/ReaderSettings.java) |
| Gen2X settings | [Gen2xController](src/main/java/com/nordicid/sampleapp/ui/Gen2xController.java) makes the configuration, [SettingsController](src/main/java/com/nordicid/sampleapp/ui/SettingsController.java) reads and writes it |
| Read and write tag memory, and change the EPC | [TagAccess](src/main/java/com/nordicid/sampleapp/tag/TagAccess.java) |
| Read barcodes | [BarcodeService](src/main/java/com/nordicid/sampleapp/accessory/BarcodeService.java) |
| Use the distance sensor | [DistanceService](src/main/java/com/nordicid/sampleapp/accessory/DistanceService.java) |
| GPIO, antenna test, health report and keyboard mode | [diagnostics](src/main/java/com/nordicid/sampleapp/diagnostics) |

### Threads

NurApi commands wait for the reader, so they must not run on the thread of the window. This is how the application
does it:

- [ReaderSession](src/main/java/com/nordicid/sampleapp/reader/ReaderSession.java) runs all commands on one worker
  thread, one after the other. `run` returns a `CompletableFuture` with the result.
- Events come on a thread of NurApi. The listeners copy the data and return at once.
- The code in `ui` uses `Platform.runLater` to change the window.
- During an inventory, events come faster than the window needs them. The inventory pane therefore reads the
  `InventoryModel` five times a second.

## Tests

`./gradlew -p sample-app build` also runs the unit tests. They need no reader.

## License

The application has the [MIT license](../LICENSE). It uses these libraries, which Gradle downloads:

| Library | License |
| --- | --- |
| [NurApi](https://nordicid.github.io/nur_nurapi_java/) and its transports | MIT |
| [JavaFX](https://openjfx.io/) | GPL version 2 with the Classpath Exception |
| [jSerialComm](https://fazecast.github.io/jSerialComm/) | Apache License 2.0 or LGPL version 3 |
| [Ikonli](https://kordamp.org/ikonli/) | Apache License 2.0 |
| [Font Awesome 5 Free](https://fontawesome.com/v5/docs/), the icons in Ikonli | SIL Open Font License 1.1 for the font, CC BY 4.0 for the icons |

If you give your application to others together with these libraries, follow their licenses.
