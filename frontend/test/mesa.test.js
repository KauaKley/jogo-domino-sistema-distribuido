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

test("uma bucha perto da borda antecipa a curva para a peça comum anterior", () => {
  const direitas = [
    { a: 1, b: 2 }, { a: 2, b: 4 }, { a: 4, b: 6 }, { a: 6, b: 3 },
    { a: 3, b: 3 }, { a: 3, b: 5 }, { a: 5, b: 5 },
  ];
  const pecas = [...direitas].reverse().map(({ a, b }) => ({ a: b, b: a })).concat(bucha, direitas);
  const centro = direitas.length;
  const posicoes = disporPecas(pecas, centro);

  for (const lado of [-1, 1]) {
    const senaDeTerno = posicoes[centro + 4 * lado];
    const buchaDeTerno = posicoes[centro + 5 * lado];
    const ternoDeQuina = posicoes[centro + 6 * lado];
    const buchaDeQuina = posicoes[centro + 7 * lado];

    assert.equal(senaDeTerno.angulo, 90);
    assert.equal(buchaDeTerno.angulo, 0);
    assert.equal(ternoDeQuina.angulo, 90);
    assert.equal(buchaDeQuina.angulo, 0);
    assert.equal(buchaDeQuina.x, senaDeTerno.x);
    assert.equal(Math.sign(buchaDeQuina.y - buchaDeTerno.y), lado);
  }
});
