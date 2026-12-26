# v0.90.1 release checks

- Windows: 228 source files; Go race tests passed. Browser checks covered system and manual language preferences, all three settings choices, and all four pages at four viewport widths (16 layout combinations). No horizontal overflow or JavaScript errors were reported in those checks.
- Android: 256 source files; the final revision was checked with four API 35 Robolectric activity tests, including default/system locale changes, manual choice and restart, dialogs, 320/360/390 widths, custom Chinese names, and lamp interactions. 40 JVM test groups / 1,954 assertions passed. The V50 lamp asset is unchanged.
- The two applications preserve their existing protocol and user settings formats. The language preference is local to each device.
- Windows and Android source archives were CRC-checked and their extracted files verified byte-for-byte. The consolidated source excludes release binaries, local settings, private signing credentials and model weights. Third-party licensing notices remain included; the original project has no selected project-wide open-source license.
- Hardware display control, physical Android devices and vendor-specific background behavior have not been validated by these automated tests. No full dependency vulnerability assessment is claimed.

`SOURCE-SHA256.txt` enumerates SHA-256 hashes for every source file except itself.
