# Homie DNS artwork

The folded path ends at the selected resolver. The lime dot merges into the path in the single-color version.

![Android TV launcher banner](../../app/src/main/res/drawable-xhdpi/banner.png)

## App resources

- [Adaptive icon](../../app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml) for API 26 and later. Both manifest icon attributes use this resource. The 108 dp foreground and background are separate gradient vectors. Both are zoomed by 72/68 around the center, so the 72 dp a launcher shows frames the mark like the [512 x 512 icon](../icon.png), which shows the central 68 units of the canvas. The zoomed mark stays inside the 66 dp safe zone. The app does not support pre-26 devices.
- [Themed icon](../../app/src/main/res/mipmap-anydpi-v33/ic_launcher.xml) adds a monochrome layer on API 33 and later.
- [VPN notification](../../app/src/main/res/drawable/ic_notification.xml) uses a 24 dp alpha mask. The system supplies its color.
- [TV banner](../../app/src/main/res/drawable-xhdpi/banner.png) is 320 x 180 with the English app name embedded. Add localized banners if the app name is translated.

## Exports

[Transparent mark](mark.svg) · [Square artwork](icon.svg) · [512 x 512 icon](../icon.png) · [1280 x 720 TV banner](tv-banner.png) · [1024 x 500 feature graphic](feature.png)

Edit [dev/brand.mjs](../../dev/brand.mjs) and run `node dev/brand.mjs` from the repository root. The generator uses Node.js, Inkscape 1.4, ImageMagick 6 (convert) and Inter Bold. No npm dependencies. It writes the vector drawables, API 33 launcher XML, SVGs and PNGs. Font substitution changes text metrics. Check the banners after rendering.

Run `./gradlew testDebugUnitTest assembleDebug assembleRelease` to check the app. Inspect round and squircle masks, themed icons, the connected VPN notification and the Leanback launcher on devices.

## README pictures

- [Hero](../readme/hero.png), 2000 x 800, at the top of the README.
- [Social preview](../readme/social-preview.png), 1280 x 640. GitHub does not read it from the tree: upload it in the repository's Settings, General, Social preview.
- [Framed screenshots](../readme) (`screen-*.png`) and the Why, How it works and Memory diagrams.

Run `dev/screenshots.sh` for the raw screenshots, then `node dev/readme-art.mjs`, both from the repository root. The second reads [mark.svg](mark.svg) and [icon.svg](icon.svg) from this folder and the screenshots from `docs/screenshots`, so run it again after `dev/brand.mjs` changes the mark. It uses Node.js, rsvg-convert, ImageMagick 7 (magick) and Inter, or Adwaita Sans when Inter is not installed. pngquant, or Python's Pillow built with libimagequant, cuts the files to a 256-color palette; oxipng packs them further.
