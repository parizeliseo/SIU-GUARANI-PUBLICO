# Novedades

Las fechas son de publicación. La app siempre se firma con **la misma clave**, así que cada versión
se instala encima de la anterior y conserva cuentas, datos y ajustes.

---

## Guaraní al día 2.5 — 11 de diciembre de 2026

**Revisa todos los días si hay una versión nueva y avisa**
- Tarea diaria propia (WorkManager, cada 24 h, con internet): busca una versión nueva en el
  repositorio aunque no haya cuenta cargada o la revisión de Guaraní esté en pausa, y la reintenta
  más tarde si no hay conexión.
- Notificación «Nueva versión de Guaraní al día: …» con las novedades y el botón **Actualizar
  ahora**; si no se actualiza, un recordatorio por día que reemplaza al aviso anterior. Se borra
  solo al actualizarse.
- Sigue la instalación automática de la 2.1 (Android 12+ sin tocar nada).
- 5 pruebas nuevas (96 en total).

---

## Guaraní al día 2.4 — 11 de diciembre de 2026

**Tablero más claro y profesional**
- Encabezado reordenado: institución en una línea con ícono, carrera con mejor tamaño, ubicación
  (año y período), hora de la última lectura y los tres botones con ícono al pie.
- *Resumen de la carrera* en una sola tarjeta: anillo de avance y los cuatro indicadores
  (promedio, aprobadas, finales pendientes, en curso) en una grilla, cada uno con su color.
- Tarjetas con borde fino y sombra suave; cada materia con una franja del color de su estado;
  «Agendar» con contorno para que la lista de exámenes no pese tanto. Igual en modo oscuro.
- La barra de secciones ahora marca *Historia* al llegar a esa parte.
- Textos: «Llamado 01» en lugar de «Llamado: Llamado 01»; «1 novedad» / «3 novedades»; no se
  repite «Materia» en cada renglón; la ubicación con dos años dice primero el menor.
- Capturas del manual renovadas.

---

## Guaraní al día 2.3 — 7 de diciembre de 2026

**Año, período y ciclo de cada materia**
- El encabezado del tablero dice dónde estás: *Cursando: 1.er año · 2.º cuatrimestre*, con cuántas
  materias de ese año aprobaste (o *Próximo en el plan* si no cursás nada).
- *Materias y calificaciones* tiene **Por año y período**: la lista agrupada como el plan, con
  «N de M aprobadas» por grupo. Cada materia muestra su año y período.
- La lectura del plan entiende año y período en columnas, en títulos antes de cada tabla y en
  renglones separadores; también ciclos (*Ciclo de Complementación Curricular*), semestres,
  trimestres, bimestres, anual, cursos de verano/invierno y módulos (*Módulo I*). Se escriben
  siempre igual: *1.er año*, *2.º cuatrimestre*, *Módulo 2*.
- La planilla exportada suma las columnas *Año* y *Período*.
- Pruebas: `AnioTest` (formas de escribir año y período, plan agrupado por títulos) y una página de
  ejemplo nueva (datos inventados). 91 pruebas en total.

---

## Guaraní al día 2.2 — 7 de diciembre de 2026

**Botón «Cambiar carrera» siempre arriba**
- En el encabezado del Tablero, al lado de *CARRERA*: botón dorado **⇄ Cambiar carrera**. En Menú y
  Guaraní, la barra de arriba con *Cambiar*. Aparece siempre que haya una cuenta.
- Corregido: en la 2.1 la barra no aparecía (se calculaba con la pestaña anterior) y solo se
  mostraba si la app ya conocía 2 carreras o más.
- Si la app conoce una sola carrera, ofrece **Buscar mis carreras**: abre Guaraní y lee el selector.

**Lectura del selector de propuestas en más instituciones**
- Antes solo se reconocía con el rótulo «Propuesta:». Ahora también: desplegables de la barra sin
  rótulo (como el de IUGNA, con ✔ en la elegida y nombres cortados con «…»), `select` de carrera y
  elementos con *propuesta*/*carrera* en su id o clase. Lo mismo para elegir la propuesta.
- La pestaña Guaraní lee el selector de cada página que abrís y guarda la lista al momento.

**Verificación**
- Pruebas nuevas: `CarreraTest` (barra, lista, crear y cambiar de cuenta), instalador de paquetes y
  resultado de la instalación (confirmación, rechazo de una confirmación falsa, falla), y dos páginas
  de ejemplo nuevas para el selector (datos inventados). 85 pruebas en total.

---

## Guaraní al día 2.1 — 3 de diciembre de 2026

**Se actualiza sola desde el repositorio**
- La revisión en segundo plano consulta GitHub cada 6 horas; si hay una versión nueva, la baja,
  comprueba su SHA-256 (y Android, la firma) y la instala con el instalador de paquetes de Android
  cuando no estás usando la app. En Android 12 o más nuevo sin tocar nada; en Android 8 a 11, con un
  toque en la notificación. Después avisa «Guaraní al día se actualizó a la …» con las novedades.
- Ajuste nuevo *Instalar las actualizaciones solas* (encendido de fábrica; respeta *Solo con Wi-Fi*).
- El botón *Actualizar* también usa el instalador de paquetes (con el instalador clásico de respaldo).
- Desde la 2.0 todavía hace falta un toque (la 2.0 no sabe instalarse sola); desde la 2.1, no.

**Cambiar de carrera con un botón**
- Barra fija arriba del Tablero, el Menú y la pestaña Guaraní con la carrera que estás viendo y el
  botón **Cambiar**: lista con todas tus propuestas (y otras cuentas), la actual marcada; un toque
  cambia de carrera o crea la cuenta de la que todavía no tiene.
- Atajo **Cambiar carrera** en el ícono de la app.
- 4 pruebas nuevas (78 en total).

---

## Guaraní al día 2.0 — 1 de diciembre de 2026

La primera versión que llega sola: desde la 1.9, la app avisa y se actualiza con un toque.

**Todo lo de Guaraní, adentro de la app**
- **Historia académica** en el tablero, movimiento por movimiento, con los mismos filtros que la
  página: *Consultas habituales* (Materias en curso, Materias aprobadas, Cursadas aprobadas, Historia
  completa) y *Filtre por* Cursadas (Promocionada, Aprobada, Desaprobada, Ausente/Libre, En curso),
  Exámenes (Aprobado, Desaprobado, Ausente) y Reconocimientos (Equivalencias aprobadas y
  desaprobadas, Aprobaciones por resolución, Créditos), con Todos / Ninguno. La app ahora distingue
  equivalencias, aprobaciones por resolución y créditos (antes los juntaba).
- **Todas tus propuestas** en el encabezado del tablero, como el selector de Guaraní: la elegida con
  ✔, las otras a un toque (cambia a su cuenta o la crea). La app toma el nombre completo de cada
  propuesta cuando la página lo tiene, aunque el menú lo muestre cortado, e ignora el ✔.
- **Sub-secciones en el Menú**: debajo de cada opción, sus secciones internas (por ejemplo, las 15
  de *Mis datos personales*: Domicilio, Datos de contacto, Estudios… y las consultas habituales de
  la *Historia académica*). Al tocar una, se abre la página en esa sección. El buscador las encuentra.
- Pestaña nueva en la barra del tablero: *Historia*.
- 3 pruebas nuevas (74 en total), con una página de *Mis datos personales* de ejemplo (datos
  inventados).

---

## Guaraní al día 1.9 — 1 de diciembre de 2026

Se instala encima de la 1.8. Es la última que hay que bajar a mano: desde esta versión la app se
actualiza sola.

- **Busca versiones nuevas sola**: dos veces por día consulta `publicado/version.json` en este
  repositorio. Si hay una versión nueva, avisa una vez («Nueva versión de Guaraní al día: …») y
  muestra en el tablero un recuadro con las novedades y el botón **Actualizar ahora**.
- **Actualizar ahora** baja el APK desde el repositorio, comprueba que su suma SHA-256 coincida con
  la publicada (si no coincide, lo descarta) y abre el instalador de Android. Android además solo lo
  instala si está firmado con la misma clave que la versión que tenés.
- La primera vez Android pide permitir *Instalar apps desconocidas* para Guaraní al día.
- En Ajustes, tarjeta **Actualizaciones**: versión instalada, interruptor para buscar solas y botón
  *Buscar actualización ahora*.
- Solo se bajan archivos de este repositorio y por https.
- 4 pruebas nuevas (71 en total).

---

## Guaraní al día 1.8 — 1 de diciembre de 2026

Se instala encima de la 1.7 y conserva cuentas y contraseñas. Corrige tres problemas.

**Se mezclaban las notas de distintas propuestas (licenciatura y diplomaturas)**
- Guaraní recuerda en la sesión la propuesta elegida, y la app compartía esa sesión con la pestaña
  Guaraní: si se cambiaba de propuesta en la página, la revisión siguiente leía la otra carrera y
  la sumaba a la misma cuenta. Además, *Mis inscripciones* trae juntas las filas de todas las
  propuestas.
- Ahora **cada cuenta sigue una sola propuesta**: antes de leer, la app la elige en Guaraní (y al
  terminar deja la que estaba); si no puede, no lee nada. Las filas de otras propuestas se
  descartan, aunque Guaraní las abrevie («Dip. Univ. en Seguridad y Desar. De Fronteras») o corte el
  nombre («Licenciatura en gestión y seguridad de l…»).
- Dos cuentas con el mismo usuario quedan en propuestas distintas. En Ajustes, *Carrera o
  propuesta* muestra la lista de propuestas del usuario.
- El tablero ofrece **+ Cuenta para …** para cada propuesta que todavía no tiene cuenta.
- La pestaña Guaraní elige sola la propuesta de la cuenta que se está viendo.
- En la primera revisión con la 1.8, lo ya mezclado se arma de nuevo, sin avisos.

**Las notificaciones no llevaban a donde decían**
- Una nota nueva abre el tablero **en esa materia** (abierta y resaltada); un examen o recordatorio,
  *Próximos exámenes*; un cambio en una página (por ejemplo, *Inasistencias*), **esa página** de
  Guaraní; una inscripción abierta, esa inscripción. Si es de otra cuenta, primero cambia de cuenta.
- Cada aviso y cada botón tienen su propio código, así Android no confunde el destino de uno con el
  de otro.

**La app se trababa**
- La lectura de la contraseña guardada por versiones anteriores abría el formato viejo de cifrado
  (lento) cada vez que buscaba un dato: ahora se pasa todo una sola vez y el archivo viejo se borra.
  Lo ya descifrado queda en memoria y la clave se prepara en segundo plano al abrir la app.
- La revisión en segundo plano ya no descifra usuario y contraseña en el hilo de la pantalla.
- El tablero se redibuja solo cuando cambia el estado de la revisión, no en cada página leída.
- Mientras revisa, una franja dorada abajo del tablero dice qué está leyendo (*«Leyendo 12 de 30:
  Historia académica»*).

- 6 pruebas nuevas de propuestas y destinos de avisos (67 en total).

---

## Guaraní al día 1.7 — 27 de noviembre de 2026

Se instala encima de la 1.6 y conserva cuentas, contraseñas y datos.

**El menú completo, como en la página**
- La pestaña Menú ahora muestra **todas** las opciones de Guaraní, también las que la página
  esconde en los desplegables. Antes se perdían porque la app leía solo el texto visible.
- Se agrupan igual que en Guaraní: *Principal*, *Reportes*, *Encuestas*, *Trámites*… en el mismo
  orden y con la cantidad de cada grupo. En el IUGNA, *Reportes* trae sus 13 opciones (actuación
  provisoria, agenda, historia académica, inasistencias, mis inscripciones, cronograma de
  evaluaciones, oferta de comisiones, plan de estudios, seguimiento de solicitud de título, de
  título en la Secretaría de Educación y de tesis, readmisión, y promedio y porcentaje de avance).

**Más opciones**
- **Widget** para la pantalla de inicio: promedio, avance, aprobadas, próximo examen, inscripción
  abierta (en dorado) y botón para revisar ahora. Se actualiza solo después de cada revisión.
- **Atajos** al mantener apretado el ícono: *Revisar ahora*, *Tablero* y *Guaraní*.
- **Evolución de tus notas:** gráfico con cada nota aprobada y tu promedio acumulado; tocando un
  punto se ve la materia.
- **Simulador de promedio:** cómo queda tu promedio si aprobás N materias con cierta nota, y qué
  promedio necesitás en las materias que te quedan para llegar a tu meta.
- **Exportar** las notas a una planilla (CSV con «;» y acentos correctos) para Excel, Google Sheets
  o LibreOffice.
- **Silencio de noche** (23 a 7 h): los avisos llegan sin sonido ni vibración.
- **Tema** claro, oscuro o igual que el teléfono, en toda la app.

**Seguridad**
- El botón del widget solo funciona si lo armó la app; los atajos solo cambian de pestaña o piden
  una revisión. La planilla se comparte por un FileProvider limitado a la carpeta de exportes.

- 10 pruebas nuevas (61 en total).

---

## Guaraní al día 1.6 — 18 de noviembre de 2026

Se instala encima de la 1.5 y conserva cuentas, contraseñas y datos. Revisión completa: más rápida,
con más capacidad y al día con Android 16.

**Más rápida**
- Cada página se lee apenas termina de cargar y queda quieta, en vez de esperar 2,2 segundos fijos.
  La app sabe cuándo terminó porque cuenta las consultas, scripts y estilos que todavía se están
  descargando (Guaraní 3 dibuja el formulario en etapas después de cargar).
- Las materias de *Inscripción a exámenes / a materias* se leen de a cuatro a la vez: 40 materias
  pasan de unos 22 segundos a unos 4.
- El visor oculto ya no descarga fuentes, audio, video ni estadísticas de terceros.
- Una lectura menos por página cuando no hay nada que desplegar.
- La clave de cifrado de la contraseña se prepara una sola vez (antes, en cada lectura).

**Más capacidad**
- Hasta 40 páginas por cuenta (antes 30) y 150 materias por página de inscripción (antes 60).
- Historial de novedades de hasta 600 entradas (antes 300).
- Los datos de cada cuenta van en archivos propios con escritura atómica y copia en memoria, en vez
  de un único archivo de preferencias que se reescribía entero en cada cambio.
- Con muchas cuentas, se reparte el tiempo: primero la que hace más tiempo que no se revisa, y
  ninguna se empieza si no alcanza el tiempo que Android da a un trabajo en segundo plano.

**Al día**
- Destino Android 16 (API 36), el que pide Google Play desde agosto de 2026; compila con Android 17.
- Android Gradle Plugin 9.5, Gradle 9.9, AndroidX Core 1.19, Material 1.14, WorkManager 2.12,
  corrutinas 1.11, Robolectric 4.18.
- La contraseña se cifra con AES-256-GCM directo sobre el Android Keystore. Reemplaza a
  *EncryptedSharedPreferences*, que Google declaró obsoleto; lo guardado se pasa solo al formato nuevo.

**Más instituciones y mejor diagnóstico**
- Se agregó **UNDEF — Facultad de la Defensa Nacional (FADENA)**. Las 28 instituciones de la lista se
  probaron contra los sitios reales.
- Si Guaraní está fuera del horario de atención (como la UNRN de noche), la app lo dice así y no lo
  toma como un cambio.
- 8 pruebas nuevas (51 en total); la compilación automática ahora también corre el análisis de código.

---

## Guaraní al día 1.5 — 15 de noviembre de 2026

Se instala encima de la 1.4.2.

- **Aviso cuando se habilita una inscripción en cualquier materia.** En *Inscripción a exámenes* e
  *Inscripción a materias*, la app ahora entra a leer cada materia (como hace la UNDEF, que lista
  todas y dice «No hay mesas habilitadas para esta actividad») y avisa apenas una tiene mesa o
  comisión: *«Inscripción a examen abierta: Geopolítica»*, con el llamado y la fecha. También avisa
  si aparece otra mesa en una materia que ya tenía. Al tocar el aviso se abre esa inscripción.
- La app solo lee: nunca inscribe ni da de baja. Si una lectura falla, conserva el estado anterior
  y no da avisos falsos.
- **Tablero:** recuadro *Inscripciones abiertas ahora* con el botón *Inscribirme*.
- 6 pruebas nuevas (43 en total), con páginas de ejemplo armadas como la inscripción a exámenes real.

---

## Guaraní al día 1.4.2 — 14 de noviembre de 2026

Se instala encima de la 1.4.1. Es una versión de seguridad, para que la app sea de confianza en
cualquier Android.

- **Solo https en toda la app**, con certificados del sistema. Las direcciones `http://` se rechazan
  en Ajustes.
- **La contraseña se completa solo en páginas https** de la institución o en el ingreso único al que
  Guaraní redirige en ese momento (antes valía cualquier página abierta en los 2 minutos siguientes).
- **Los botones de las notificaciones van firmados** con una clave aleatoria de la instalación: otra
  app no puede abrir Guaraní al día para compartir o agendar textos propios.
- Visores web sin acceso a archivos, con *Navegación segura* y sin contenido mixto; desde Guaraní
  solo se abren afuera enlaces de correo, teléfono, SMS y mapas.
- Firma con los esquemas v2 y v3 de Android.
- README con la huella del certificado y la suma SHA-256 del APK; sección *Seguridad*.
- 7 pruebas automáticas nuevas de seguridad (37 en total).

---

## Guaraní al día 1.4.1 — 14 de noviembre de 2026

Se instala encima de la 1.4. Es una versión de diseño: todo se ve más ordenado y más claro.

- **Ajustes en tarjetas:** Cuenta, Datos de la cuenta, Revisiones, Avisos y Avanzado. Cada campo
  tiene ícono y una ayuda corta debajo, y la carrera leída de Guaraní se ve en el campo.
- **Las opciones de Revisiones y Avisos se guardan solas.** Ya no hay un botón «Guardar» aparte.
- Botones con nombres más claros: *Guardar cambios y revisar*, *Probar una notificación*,
  *Revisar todas las cuentas ahora*, *Empezar de cero sin avisar*.
- **Tablero:** barra fija para saltar a Resumen, Exámenes, Materias, Novedades y Documentos, con
  la cantidad de cada uno; cada sección con su ícono.
- **Menú:** mismo encabezado que el tablero, con institución y carrera; buscador; las secciones
  del alumno agrupadas en Inscripciones, Reportes, Trámites y Comunicación, cada una con ícono.
- Colores propios de la app en claro y oscuro, y barra inferior con los nombres siempre visibles.
- Manual actualizado con capturas reales de Ajustes.

---

## Guaraní al día 1.4 — 13 de noviembre de 2026

Se instala encima de la 1.3.2. La primera revisión después de actualizar vuelve a leer todo y no
manda avisos, para no dar novedades falsas.

- **Sonido propio para las calificaciones nuevas** (tres notas, distinto del resto) con vibración,
  en un canal nuevo *Calificaciones nuevas*. Botón en Ajustes para cambiar el tono.
- **Reportes completos:** la app pide *Historia completa* y expande el plan de estudio, y entiende
  el formato oficial de SIU Guaraní 3 (plan, historia académica, actuación provisoria, mis
  inscripciones). El tablero muestra **todas las materias del plan**, incluidas las pendientes, con
  la historia de cada una (cursada, exámenes, promoción, equivalencia) y la marca *provisoria*.
- **Avisos de calificación más claros:** «examen aprobado con 8», «cursada aprobada con 7 (queda
  el final)», «nota provisoria…». Cada nota se avisa una sola vez.
- **Compartir calificaciones** por WhatsApp, mail, etc.: todas, las de un filtro o la de un aviso.
- **Exámenes y Google Calendar:** las fechas de *Mis inscripciones* aparecen en *Próximos
  exámenes*, con aviso de fecha nueva y recordatorios una semana antes, el día anterior y el mismo
  día. *Agendar* las pasa al calendario del teléfono, sin pedir permisos.
- **PDF originales:** sección *Documentos oficiales* con los PDF y comprobantes que ofrece
  Guaraní; se descargan del sitio sin modificar y se pueden abrir o compartir. Botón para guardar
  cualquier pantalla de Guaraní como PDF.
- **Carrera e institución siempre a la vista:** la app lee la propuesta elegida y la muestra en el
  tablero, el menú, la pestaña Guaraní y los avisos. Se puede escribir otro nombre en Ajustes, y
  avisa si el usuario tiene más de una propuesta.
- **Actualización automática al abrir la app** si la última lectura tiene más de 10 minutos.
- **Diseño nuevo del tablero:** encabezado con institución y carrera, indicadores con su origen,
  buscador y filtros de materias, modo oscuro, y redibujo solo cuando cambian los datos.
- Seguridad: los datos y contraseñas tampoco viajan al pasar las apps a un teléfono nuevo.
- 29 pruebas automáticas (antes 7), con páginas de prueba según la documentación del SIU.

---

## Manual de uso — 12 de noviembre de 2026

- Nuevo **manual de uso completo** en PDF (`publicado/Manual-Guarani-al-dia.pdf`) y para leer en
  línea (`docs/manual/MANUAL.md`): instalación paso a paso, cuentas, las cuatro pestañas, avisos,
  sesión abierta, contraseña y privacidad, ajustes uno por uno y problemas frecuentes. La app no
  cambia (sigue en 1.3.2).

---

## Guaraní al día 1.3.2 — 12 de noviembre de 2026

- **Arreglo importante: no se podía escribir en Ajustes.** La lista de cuentas recargaba los
  campos sin parar y borraba lo que se iba escribiendo, así que no se podía cargar ninguna cuenta.
- La pantalla se acomoda al teclado y a los bordes del teléfono (Android 15).
- La app abre aunque falle algo del arranque en segundo plano.
- Prueba automática nueva que abre la app como recién instalada y escribe en Ajustes, para que
  esta falla no vuelva.

---

## Guaraní al día 1.3.1 — 12 de noviembre de 2026

- Se suma el **IUPA** (Instituto Universitario Patagónico de las Artes) a la lista: ya son 27
  instituciones comprobadas.

---

## Guaraní al día 1.3 — 12 de noviembre de 2026

- **Sesión siempre abierta:** la app toca Guaraní cada 8 minutos para que la sesión no venza. Si
  igual vence y la contraseña está guardada, vuelve a entrar en el momento; si no, avisa una vez.
- **Vigilancia permanente** (opcional): notificación fija que impide que Android cierre la app,
  para teléfonos con ahorro de batería agresivo. Se retoma sola al prender el teléfono.
- **Avisos por tema**, con título claro y canal propio: calificaciones nuevas, cambios en el plan
  de estudios, inscripción a exámenes abierta o cerrada, mesas de examen nuevas, inscripción a
  materias, mensajes y encuestas. Estos temas se avisan siempre; el interruptor de Ajustes solo
  apaga «otros cambios».

---

## Guaraní al día 1.2 — 12 de noviembre de 2026

La app deja de ser solo para el IUGNA: sirve para **cualquier institución que use SIU Guaraní**.
Se instala encima de la 1.1 y la cuenta que ya tenías pasa sola, con sus notas y novedades, a ser la
primera cuenta.

- **Varias cuentas:** una por facultad o institución, o más de un usuario en la misma. Cada una
  tiene sus datos, su menú y sus avisos; con varias, arriba del tablero aparece un selector.
- **Lista de 26 instituciones** comprobadas contra el sitio real, más la opción de pegar la
  dirección de cualquier otro Guaraní. Formulario en GitHub para pedir que se sume una.
- **Guardar la contraseña es opcional** y queda cifrada con el Android Keystore. Si entrás a mano
  desde la pestaña Guaraní, la app pregunta si querés guardarla.
- **Ingreso único institucional** (SAML/CAS, el botón «Acceder» de UTN-FRBA o UNQ): la app lo
  sigue sola, en segundo plano y en la pestaña Guaraní.
- Las **materias se leen solas** de la historia académica, para cualquier carrera.
- El menú público (fechas de examen, horarios, validador, recuperar contraseña) se lee de la
  portada de cada institución.
- Si dos cuentas son del mismo Guaraní, la app cierra la sesión de una antes de abrir la otra.

---

## Guaraní al día 1.1 — 12 de noviembre de 2026

Primera versión publicada: aplicación Android para el SIU Guaraní del IUGNA.

- Tablero con promedio, avance, novedades, fechas, bandeja y estado de cada materia.
- Pestaña **Menú** con todas las secciones de Guaraní: las del alumno (se leen del menú real) y
  las públicas (Fechas de Examen, Horarios de Cursadas, Validador de Certificados, ayuda y acceso).
- Guaraní completo dentro de la app, con ingreso automático, descargas y subida de archivos.
- Revisión en segundo plano cada 15 minutos a 6 horas, y avisos en cuatro canales: notas y actas;
  inscripciones, períodos y vencimientos; otros cambios; y estado de la sesión.
- Comprobación automática en GitHub que compila la app y prueba el lector de notas.
