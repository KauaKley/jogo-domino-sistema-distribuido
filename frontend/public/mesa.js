// As medidas são relativas ao lado curto de uma peça. As duas pontas da mesa
// serpenteiam em regiões opostas, com a peça de abertura fixa no centro.
const LIMITE_HORIZONTAL = 9.5;
const DISTANCIA_VERTICAL_MINIMA = 2;
export const UNIDADES_DO_FELTRO = 23;

export function disporPecas(mesa, indiceAbertura) {
  if (!mesa.length) return [];

  const resultado = new Array(mesa.length);
  const abertura = mesa[indiceAbertura];
  const buchaInicial = abertura.a === abertura.b;
  resultado[indiceAbertura] = { x: 0, y: 0, angulo: buchaInicial ? 90 : 0 };

  for (const lado of [-1, 1]) {
    let x = lado * (buchaInicial ? 0.5 : 1);
    let y = 0;
    let ultimaLinha = 0;
    let direcaoHorizontal = lado;
    let naVertical = false;
    let anteriorBucha = buchaInicial;

    for (let indice = indiceAbertura + lado; mesa[indice]; indice += lado) {
      const bucha = mesa[indice].a === mesa[indice].b;
      const comprimento = bucha ? 1 : 2;
      // Reserve espaço para encaixar outra peça em linha reta depois de uma bucha.
      const espacoDepoisDaBucha = bucha ? 2 : 0;
      const chegouAoLimite = naVertical
        ? lado * (y - ultimaLinha) >= DISTANCIA_VERTICAL_MINIMA - (bucha ? 0.5 : 0)
        : direcaoHorizontal * x + comprimento + espacoDepoisDaBucha > LIMITE_HORIZONTAL;
      const virar = chegouAoLimite && !anteriorBucha;

      // Numa curva, a metade interna da peça recebe o encaixe pelo lado.
      // Uma bucha fica atravessada à nova direção e recebe o encaixe pela extremidade.
      if (virar) {
        if (naVertical) {
          y += lado * (bucha ? 1 : 0.5);
          direcaoHorizontal *= -1;
          x -= direcaoHorizontal * 0.5;
          ultimaLinha = y;
        } else {
          x += direcaoHorizontal * (bucha ? 1 : 0.5);
          y -= lado * 0.5;
        }
        naVertical = !naVertical;
      }

      const passoX = naVertical ? 0 : direcaoHorizontal * comprimento / 2;
      const passoY = naVertical ? lado * comprimento / 2 : 0;
      const angulo = naVertical
        ? (bucha ? 0 : 90)
        : (bucha ? 90 : direcaoHorizontal === lado ? 0 : 180);
      resultado[indice] = { x: x + passoX, y: y + passoY, angulo };
      x += 2 * passoX;
      y += 2 * passoY;
      anteriorBucha = bucha;
    }
  }
  return resultado;
}
