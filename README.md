# Bolsillo

Registro de gastos e ingresos con widget. Te dice cuánto llevas gastado en la quincena y en el mes, cuánto te entró y en qué se te fue más. Los bancos los eliges tú.

Tus datos no pasan por aquí: se quedan en tu teléfono (Android) o en tu iCloud (iPhone). Este repositorio solo tiene el código de la app.

## iPhone (con la app gratuita Scriptable)

1. Instala **Scriptable** desde la App Store.
2. En Scriptable toca **+** para crear un script nuevo, pega esto y pulsa ▶︎:

```js
// Instalador de Bolsillo: ejecútalo una vez y luego puedes borrarlo.
const url = "https://raw.githubusercontent.com/identikadesigns-commits/bolsillo/main/Bolsillo-iPhone.js";
const code = await new Request(url).loadString();
if (!code.startsWith("// Bolsillo para iPhone (Scriptable)")) throw new Error("No se pudo descargar Bolsillo. Revisa la conexión y vuelve a intentarlo.");
const fm = FileManager.iCloud();
fm.writeString(fm.joinPath(fm.documentsDirectory(), "Bolsillo.js"), code);
const a = new Alert(); a.title = "Bolsillo instalado"; a.message = "Abre «Bolsillo» en la lista de scripts para empezar. Este instalador ya se puede borrar."; a.addAction("OK"); await a.present();
```

3. Abre **Bolsillo** en la lista: te pide tus bancos. Acepta las notificaciones.
4. Mantén pulsada la pantalla de inicio → **+** → **Scriptable** → tamaño mediano → toca el widget → en *Script* elige **Bolsillo**.

**Actualizaciones:** son automáticas. El widget revisa cada 12 horas y la app cada vez que la abres; cuando hay versión nueva, se instala sola y te llega una notificación.

## Android

Instala el APK de la última versión publicada.
