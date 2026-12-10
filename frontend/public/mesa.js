// Medidas em unidades do lado curto. Cada ponta serpenteia para um lado
// do feltro, com a peça de abertura no centro.
const LIMITE_HORIZONTAL = 9;
const DISTANCIA_VERTICAL_MINIMA = 2;
export const UNIDADES_DO_FELTRO = 23;

const ehBucha = (peca) => Boolean(peca && peca.a === peca.b);

function dobraHorizontal(mesa, indice, lado, x, direcao, anteriorBucha) {
  if (ehBucha(mesa[indice])) return false;
  const espaco = LIMITE_HORIZONTAL - direcao * x;
  if (espaco < 2) return true;
  if (anteriorBucha) return false;

  // Olhe até a próxima oportunidade de dobrar numa peça comum sem uma bucha
  // atrás. Se o trecho reto não couber, a peça comum atual faz a curva.
  let necessario = 2;
  for (let proxima = indice + lado; ehBucha(mesa[proxima]); proxima += 2 * lado) {
    necessario += 3;
  }
  return necessario > espaco;
}

export function disporPecas(mesa, indiceAbertura) {
  if (!mesa.length) return [];

  const comFolga = tracarCorrente(mesa, indiceAbertura, Infinity);
  const [topo, base] = limitesVerticais(comFolga);
  if (base - topo <= UNIDADES_DO_FELTRO) return ajustarAltura(comFolga, topo, base);

  // Numa sequência longa de peças comuns alternadas com buchas, a
  // coluna pode precisar voltar mais cedo para caber no feltro.
  const compacta = tracarCorrente(mesa, indiceAbertura, 2.5);
  return ajustarAltura(compacta, ...limitesVerticais(compacta));
}

function limitesVerticais(pecas) {
  let topo = 0;
  let base = 0;
  for (const { y, angulo } of pecas) {
    const meiaAltura = angulo === 90 ? 1 : 0.5;
    topo = Math.min(topo, y - meiaAltura);
    base = Math.max(base, y + meiaAltura);
  }
  return [topo, base];
}

function ajustarAltura(pecas, topo, base) {
  const margem = UNIDADES_DO_FELTRO / 2;
  const deslocamento = Math.max(0, base - margem) + Math.min(0, topo + margem);
  if (!deslocamento) return pecas;
  return pecas.map((peca) => ({
    ...peca,
    y: peca.y - deslocamento,
    ...(peca.saida && { saida: { x: peca.saida.x, y: peca.saida.y - deslocamento } }),
  }));
}

function tracarCorrente(mesa, indiceAbertura, limiteDepoisDaBucha) {
  const resultado = new Array(mesa.length);
  const buchaInicial = ehBucha(mesa[indiceAbertura]);
  resultado[indiceAbertura] = { x: 0, y: 0, angulo: buchaInicial ? 90 : 0 };

  for (const lado of [-1, 1]) {
    let x = lado * (buchaInicial ? 0.5 : 1);
    let y = 0;
    let ultimaLinha = 0;
    let direcaoHorizontal = lado;
    let naVertical = false;
    let anteriorBucha = buchaInicial;

    for (let indice = indiceAbertura + lado; mesa[indice]; indice += lado) {
      const bucha = ehBucha(mesa[indice]);
      const comprimento = bucha ? 1 : 2;
      const distanciaVertical = lado * (y - ultimaLinha);
      const virar = naVertical
        ? !bucha && distanciaVertical >= DISTANCIA_VERTICAL_MINIMA &&
          (!anteriorBucha || distanciaVertical >= limiteDepoisDaBucha)
        : dobraHorizontal(mesa, indice, lado, x, direcaoHorizontal, anteriorBucha);

      // A curva sempre é feita por uma peça comum. Sua metade interna
      // se conecta de lado à peça anterior.
      if (virar) {
        if (naVertical) {
          y += lado * 0.5;
          direcaoHorizontal *= -1;
          x -= direcaoHorizontal * 0.5;
          ultimaLinha = y;
        } else {
          x += direcaoHorizontal * 0.5;
          y -= lado * 0.5;
        }
        naVertical = !naVertical;
      }

      const passoX = naVertical ? 0 : direcaoHorizontal * comprimento / 2;
      const passoY = naVertical ? lado * comprimento / 2 : 0;
      const angulo = naVertical
        ? (bucha ? 0 : 90)
        : (bucha ? 90 : direcaoHorizontal === lado ? 0 : 180);
      const centroX = x + passoX;
      const centroY = y + passoY;
      x += 2 * passoX;
      y += 2 * passoY;
      resultado[indice] = {
        x: centroX,
        y: centroY,
        angulo,
        saida: { x: x + (naVertical ? 0 : direcaoHorizontal * 0.5), y: y + (naVertical ? lado * 0.5 : 0) },
      };
      anteriorBucha = bucha;
    }
  }
  return resultado;
}
