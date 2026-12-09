import assert from "node:assert/strict";
import test from "node:test";
import { disporPecas } from "../public/mesa.js";

const comum = { a: 1, b: 2 };
const bucha = { a: 1, b: 1 };
const ponta = [comum, comum, comum, comum, bucha, comum, comum, comum, bucha, comum];
const mesa = [...ponta].reverse().concat(bucha, ponta);
const abertura = ponta.length;

test("crescer pelas duas pontas preserva as coordenadas das peças já jogadas", () => {
  const anterior = disporPecas(mesa.slice(1, -1), abertura - 1);
  assert.deepEqual(disporPecas(mesa, abertura).slice(1, -1), anterior);
});

test("buchas ficam atravessadas nas retas e nas curvas para cima e para baixo", () => {
  const posicoes = disporPecas(mesa, abertura);
  for (const lado of [-1, 1]) {
    const buchaNaCurva = posicoes[abertura + 5 * lado];
    const comumDepoisDaBucha = posicoes[abertura + 6 * lado];
    const buchaNaReta = posicoes[abertura + 9 * lado];

    assert.equal(comumDepoisDaBucha.x, buchaNaCurva.x);
    assert.equal(Math.sign(comumDepoisDaBucha.y - buchaNaCurva.y), lado);
    assert.equal(comumDepoisDaBucha.angulo, 90);
    assert.equal(buchaNaCurva.angulo, 0);
    assert.equal(buchaNaReta.y, posicoes[abertura + 8 * lado].y);
    assert.equal(buchaNaReta.angulo, 90);
  }
});

test("a curva espera uma peça reta depois de uma bucha perto da borda", () => {
  const pecasNaPonta = [comum, comum, comum, bucha, comum, comum];
  const pecas = [...pecasNaPonta].reverse().concat(bucha, pecasNaPonta);
  const centro = pecasNaPonta.length;
  const posicoes = disporPecas(pecas, centro);

  for (const lado of [-1, 1]) {
    const buchaNaReta = posicoes[centro + 4 * lado];
    const retaDepoisDaBucha = posicoes[centro + 5 * lado];
    const curva = posicoes[centro + 6 * lado];
    assert.equal(buchaNaReta.angulo, 90);
    assert.equal(retaDepoisDaBucha.y, buchaNaReta.y);
    assert.equal(retaDepoisDaBucha.angulo, 0);
    assert.equal(Math.sign(curva.y - retaDepoisDaBucha.y), lado);
    assert.equal(curva.angulo, 90);
  }
});
