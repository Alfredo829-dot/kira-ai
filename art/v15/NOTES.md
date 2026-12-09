# Kira v1.5 3D — notas de trabajo (executor)
- Box solo CPU (8 cores, 15GB). Sin GPU -> TRELLIS/Hunyuan3D-tex/InstantMesh no corren aquí.
- Plan: cuerpo MakeHuman (MPFB2, CC0) en Blender headless + ropa/arnés proyectando las vistas de referencia,
  coletas/trenzas procedurales con cadenas de huesos, máscara = cascarón con textura proyectada del frente + ojos emisivos (shader).
- Render en app: WebView + three.js (offline, en assets) ; fallback "Modo 2D ligero" = Stage.java.
- Recorte 2D: mask-birefnet-general.png (bueno). up1080.png = ESRGAN limpio 1080x1920.
- Idle base = moves1.mp4 (frente). SIEMPRE de frente a la cámara: nada de perfil ni giro; solo ladeos/miradas chicas de cabeza que regresan al frente. Cámara default plano medio (muslos pa arriba).
- Blender 4.2.9 en ~/tools/blender, MPFB2 instalado (user_default). art3d/: s1_human.py (cuerpo), s2_export.py (pose+npz), raster.py, bake.py
