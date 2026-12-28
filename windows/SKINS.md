# Studio finishes · 台灯与界面皮肤

Settings → Appearance → Skin. 设置 → 应用外观 → 皮肤。Windows and Android remember their selections independently; this preference does not change the monitor’s real brightness or color temperature. The original finish remains available.

| 皮肤 | Finish | Material and story |
| --- | --- | --- |
| 云瓷 | Cloud Porcelain | A fine blue rim and satin silver recall the cool glaze of [Amakusa porcelain](https://www.muji.com/sg/products/cmdty/detail/4547315873739). 清晨的淡蓝釉色把房间里的光衬得很干净。 |
| 羊年新春 | Year of the Goat | Lacquer, pale gold and a hand-drawn curling horn reference the *Three Rams* springtime motif in [The Met collection](https://www.metmuseum.org/art/collection/search/39730). 朱漆与金纹，取意三阳开泰。 |
| 松雾 | Pine Mist | A muted green shell and a small flash of brass, inspired by the [Anglepoise National Trust sage finish](https://www.anglepoise.com/product/original-1227-desk-lamp-national-trust-edition-sage-green/). 松林薄雾散去，枝叶间留下温润的金色。 |
| 暮蓝 | Midnight Blue | Opal light held inside a deep blue silhouette. A color study after the [Louis Poulsen PH 2/1](https://www.louispoulsen.com/en/c/indoor-lighting/table-lamps/ph-21-table-lamp?v=91418-5744611190-01). 蓝调时刻，银色关节托起一盏暖灯。 |
| 黑曜 | Obsidian | Fine copper glints on a charcoal shell, informed by the reflection of [Tom Dixon copper lighting](https://www.tomdixon.net/eu/lighting/event-spaces/melt-fat-cone-table-light-copper-polished-polycarbonate-mes02co-tun01m2). 黑曜石与铜在暗处留下细微的反光。 |

All patterns and renderer finishes are original. The links describe visual references only. The interface uses [Apple’s material guidance](https://developer.apple.com/design/human-interface-guidelines/materials) as a reference for surface hierarchy and legibility. No downloaded textures, tracking, or online skin services are used.

To reproduce the Windows gallery, run scripts/make-skin-fixture.py from a scratch directory, then run scripts/skin-gallery.mjs and scripts/skin-settings-gallery.mjs there with Node and a local Chromium or Edge installation. The tests use a temporary browser profile and anonymous fixture data; they do not attach to an existing session.
