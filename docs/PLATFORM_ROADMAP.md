# ROKHOU CINEMA — Multi-platform roadmap

## Product direction

ROKHOU CINEMA is intended to become a unified entertainment experience across screens, not an Android-TV-only IPTV player.

The product identity, navigation model, content organization, and visual language should remain consistent. Layout and input behavior must adapt to each platform rather than forcing one screen design everywhere.

## Supported platform targets

| Platform | Delivery approach | Primary interaction |
| --- | --- | --- |
| Android TV / Google TV | Native Android TV experience | D-pad and remote |
| Android TV Box | Native Android experience, with TV and touch layouts as appropriate | Remote, optionally touch |
| Android phones | Responsive Android mobile experience | Touch |
| Android tablets | Responsive Android tablet experience | Touch |
| Windows / desktop PCs | Dedicated desktop/web-compatible client after platform assessment | Mouse, keyboard, remote where supported |
| Samsung Smart TVs | Samsung Tizen application, subject to SDK, store and device requirements | TV remote |
| LG Smart TVs | LG webOS application, subject to SDK, store and device requirements | TV remote |

Platform support is a roadmap commitment, not a claim that every platform is already implemented or certified. Each target needs its own build, device testing, and distribution review.

## Shared product principles

- Preserve the ROKHOU CINEMA brand and premium cinematic visual identity.
- Keep IPTV functionality available while evolving the home screen into a launcher-style entertainment hub.
- Provide a TV-first interface with clear focus states and reliable remote navigation.
- Provide touch-first responsive layouts on phones and tablets.
- Keep user-added subscriptions and settings understandable and manageable.
- Respect platform restrictions; do not promise that an app can replace the system launcher on devices that do not permit it.

## Delivery phases

1. Stabilize and field-test the current signed Android release on representative Android TV boxes and phones.
2. Improve adaptive layouts, remote navigation, touch behavior, accessibility, and startup/recovery behavior in the Android app.
3. Implement the launcher-style home experience for supported Android TV / Google TV devices, with an opt-in default-home setup where Android permits it.
4. Establish a shared platform-neutral product specification and reusable service/API contracts.
5. Build and test separate Samsung Tizen and LG webOS clients against their respective SDKs and distribution requirements.
6. Assess and deliver a Windows/desktop client, then expand device coverage through a documented compatibility matrix.

## Release quality gates

A platform is not marked supported merely because it compiles. Each release must pass:

- Build and package verification.
- Install, launch, upgrade, and recovery checks on target hardware or emulators.
- Navigation tests for the platform's primary input method.
- Playback checks using test streams and content the user is authorized to access.
- Screen-size, orientation, performance, and memory checks appropriate to the device.
- Clear release notes describing tested devices and known limitations.
