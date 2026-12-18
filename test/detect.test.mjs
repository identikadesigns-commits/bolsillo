// Prueba el lector de avisos de bancos (el bloque DETECT de app/src/main/assets/app.html).
// Uso:  node test/detect.test.mjs
// OJO: estos textos son de ejemplo, escritos imitando formatos típicos; NO son avisos reales copiados de cada banco.
// Cuando tengas avisos reales, agrégalos aquí (sin nombres ni números de cuenta) antes de tocar las reglas.
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const html = readFileSync(fileURLToPath(new URL("../app/src/main/assets/app.html", import.meta.url)), "utf8");
const block = html.split("/*DETECT-START*/")[1].split("/*DETECT-END*/")[0];
const DETECT = new Function(block + "\nreturn DETECT;")();

// [texto, esperado]  esperado = null (no es movimiento) o {t, a, who?}
const CASES = [
  ["Enviaste $50.000 a JUAN PEREZ", { t: "g", a: 50000, who: "Juan Perez" }],
  ["Recibiste $120.000 de MARIA GOMEZ. Saldo disponible $340.500", { t: "i", a: 120000, who: "Maria Gomez" }],
  ["Bancolombia: Compraste $8.500,00 en TIENDA D1 con tu T.Deb *1234, 18/12/2026 08:31.", { t: "g", a: 8500, who: "Tienda D1" }],
  ["Bancolombia le informa Transferencia por $46.300 a cuenta *9876. 18/12/2026", { t: "g", a: 46300 }],
  ["Pagaste $ 2.950 en Transmilenio", { t: "g", a: 2950, who: "Transmilenio" }],
  ["Te enviaron $1.850.000 desde Bancolombia", { t: "i", a: 1850000, who: "Bancolombia" }],
  ["Retiraste $200.000 en cajero. Tu saldo es $90.000", { t: "g", a: 200000 }],
  ["Pago exitoso por COP 75,000 a Claro", { t: "g", a: 75000, who: "Claro" }],
  ["Tu saldo disponible es $500.000. Compraste $30.000 en Rappi", { t: "g", a: 30000, who: "Rappi" }],
  ["Abono de nómina por $2.300.000", { t: "i", a: 2300000 }],
  ["Devolución de $15.990 en tu tarjeta", { t: "i", a: 15990 }],
  ["Pago recibido $40.000", { t: "i", a: 40000 }],
  // no son movimientos
  ["Tu clave dinámica es 123456. No la compartas", null],
  ["Gana hasta $50.000 de descuento en tu próxima compra", null],
  ["Tu código de verificación es 4455", null],
  ["Hola, ¿cómo vas?", null],
  ["Recuerda pagar tu tarjeta antes del 20", null],
];

let fail = 0;
for (const [text, want] of CASES) {
  const got = DETECT.parse(text);
  let ok;
  if (want === null) ok = got === null;
  else ok = !!got && got.t === want.t && got.a === want.a && (want.who === undefined || got.who === want.who);
  if (!ok) { fail++; console.log("FALLA:", JSON.stringify(text), "\n  esperado", JSON.stringify(want), "\n  obtuvo  ", JSON.stringify(got)); }
}
// banco: por el nombre de la app o del texto, el nombre más largo gana
const banks = [{ id: "n", name: "Nequi" }, { id: "b", name: "Bancolombia" }, { id: "e", name: "Efectivo" }];
const bk = (p, id) => { const r = DETECT.bank(p, banks); if ((r ? r.id : undefined) !== id) { fail++; console.log("FALLA banco:", JSON.stringify(p), "→", r && r.id, "esperado", id); } };
bk({ app: "Nequi", title: "", text: "Enviaste $5.000" }, "n");
bk({ app: "Mensajes", title: "", text: "Bancolombia: Compraste $8.500" }, "b");
bk({ app: "Daviplata", title: "", text: "Pagaste $1.000" }, undefined);

console.log(fail ? `\n${fail} prueba(s) fallaron de ${CASES.length + 3}` : `OK · ${CASES.length + 3} pruebas`);
process.exit(fail ? 1 : 0);
