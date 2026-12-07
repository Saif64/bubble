# Motion (v1.1)
Screens stay stateless: they take `avatarModifier` / `nameModifier`, and only routes know about hero keys. No modifier may change layout when there is no shared scope, so goldens stay valid.
