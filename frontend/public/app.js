import { disporPecas, UNIDADES_DO_FELTRO } from "./mesa.js";

const buscarElementoPorId = (id) => document.getElementById(id);
function novoId() {
  return Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) =>
    byte.toString(16).padStart(2, "0"),
  ).join("");
}
const idSalvo = sessionStorage.getItem("domino-id");
let id = idSalvo || novoId();
const aba = novoId();
const canal = new BroadcastChannel("domino-abas");
let verificando = Boolean(idSalvo);
let duplicada = false;
canal.onmessage = ({ data }) => {
  if (data.id !== id || data.aba === aba) return;
  if (data.tipo === "consulta" && (!verificando || aba < data.aba)) {
    canal.postMessage({ tipo: "ocupado", id, aba, destino: data.aba });
  }
  if (data.tipo === "ocupado" && data.destino === aba) duplicada = true;
};
if (verificando) {
  canal.postMessage({ tipo: "consulta", id, aba });
  await new Promise((resolve) => setTimeout(resolve, 200));
  if (duplicada) {
    id = novoId();
    sessionStorage.removeItem("domino-sala");
    sessionStorage.removeItem("domino-nome");
  }
}
verificando = false;
sessionStorage.setItem("domino-id", id);
let sala = sessionStorage.getItem("domino-sala") || "",
  nome = sessionStorage.getItem("domino-nome") || "",
  estado = null,
  selecionada = null,
  ocupado = false;
const modos = { DUPLAS: "Duplas", DUELO: "Duelo", TRIO: "Trio" };
const aceitaCava = (modo) => modo === "DUELO" || modo === "TRIO";
const escolhaInicial = () => document.querySelector('input[name="modo"]:checked').value;
const soloEscolhido = () => escolhaInicial() === "SOLO";
const modoEscolhido = () => soloEscolhido()
  ? document.querySelector('input[name="formato-solo"]:checked').value
  : escolhaInicial();
const cavaEscolhida = () => aceitaCava(modoEscolhido()) && buscarElementoPorId("com-cava").checked;
const convite = new URLSearchParams(location.search).get("sala")?.trim().toUpperCase();
if (convite && convite !== sala) sala = "";
buscarElementoPorId("nome").value = nome;
buscarElementoPorId("codigo").value = convite || sala;

function atualizarModo() {
  buscarElementoPorId("formatos-solo").hidden = !soloEscolhido();
  buscarElementoPorId("opcao-cava").hidden = !aceitaCava(modoEscolhido());
  buscarElementoPorId("criar").textContent = soloEscolhido() ? "Começar partida" : "Criar sala";
}
for (const grupo of document.querySelectorAll(".modos")) grupo.onchange = atualizarModo;
atualizarModo();

function mostrarRegras(modo, cava, solo) {
  const regras = ["Encaixe uma peça com o mesmo número em uma das pontas."];
  if (modo === "DUPLAS") {
    const participantes = solo
      ? "Você e uma máquina formam uma dupla contra outras duas máquinas."
      : "Quatro pessoas formam duas duplas.";
    regras.unshift(participantes + " São sete peças por jogador. Quem tem [1|1] abre a primeira rodada.");
    regras.push("Sem encaixe, o turno passa automaticamente.");
  } else {
    const quantidade = cava ? 7 : modo === "DUELO" ? 14 : 9;
    const participantes = {
      DUELO: solo ? "Você contra uma máquina." : "Duas pessoas, uma contra a outra.",
      TRIO: solo ? "Você e duas máquinas, todos contra todos." : "Três pessoas, todos contra todos.",
    };
    regras.unshift(participantes[modo] + " Cada jogador recebe " + quantidade + " peças. Quem tem [1|1] abre a primeira rodada.");
    if (cava) {
      regras.push("A cava começa com " + (modo === "DUELO" ? 14 : 7) + " peças. Sem encaixe, compre uma única peça no seu turno. Se ela encaixar, você pode jogá-la. Se ela não encaixar, a vez passa automaticamente.");
    } else {
      if (modo === "TRIO") regras.push("Uma peça fica fora da rodada.");
      regras.push("Sem encaixe, o turno passa automaticamente.");
    }
  }
  regras.push(
    "A partida segue pelo número de rodadas necessário até que um jogador ou uma dupla alcance pelo menos 3 pontos.",
    "Batida comum vale 1 ponto, buchada e lasquinê valem 2, e preso vale 3.",
    "Se o jogo fechar, quem tiver a menor soma na mão ganha 3 pontos. Nas duplas, essa pontuação vai para a dupla da pessoa. Em caso de empate na menor soma, quem fechou a mesa ou sua dupla fica fora do desempate. Se sobrarem empatados, a rodada fica sem pontuação.",
    "Quem vence a rodada abre a seguinte. Se a rodada ficar empatada, abre quem jogaria depois de quem fechou."
  );
  if (solo) regras.push("Cada máquina espera cinco segundos antes de jogar.");
  regras.push("Você tem dois minutos por turno. Se o tempo acabar, o jogo escolhe uma peça válida da mão ao acaso. Com cava, compra uma peça se necessário.");
  buscarElementoPorId("titulo-regras").textContent = "Regras · " + (solo ? "Solo · " : "") + modos[modo];
  buscarElementoPorId("lista-regras").replaceChildren(...regras.map((regra) => {
    const item = document.createElement("li");
    item.textContent = regra;
    return item;
  }));
  buscarElementoPorId("regras").showModal();
}

buscarElementoPorId("regras-inicio").onclick = () => mostrarRegras(modoEscolhido(), cavaEscolhida(), soloEscolhido());
buscarElementoPorId("regras-partida").onclick = () => mostrarRegras(estado.modo, estado.comCava, estado.solo);

let geracao = 0;
let ultimoErroDaConsulta = "";
let fimDaContagem = 0;

function atualizarContagem() {
  const relogio = buscarElementoPorId("relogio-turno");
  const barra = buscarElementoPorId("barra-turno");
  const milissegundos = estado?.tempoRestanteMs;
  relogio.hidden = barra.hidden = milissegundos == null;
  if (relogio.hidden) return;
  const restante = estado.fase === "PAUSADA" ? milissegundos : fimDaContagem - performance.now();
  const segundos = Math.max(0, Math.ceil(restante / 1000));
  const texto = Math.floor(segundos / 60) + ":" + String(segundos % 60).padStart(2, "0");
  if (relogio.textContent !== texto) relogio.textContent = texto;
  const maquina = estado.jogadores.some((jogador) => jogador.assento === estado.vez && jogador.bot);
  const urgente = !maquina && segundos <= 10;
  relogio.classList.toggle("urgente", urgente);
  barra.classList.toggle("urgente", urgente);
  barra.style.setProperty("--proporcao", Math.max(0, Math.min(1, restante / (maquina ? 5000 : 120000))));
}
setInterval(atualizarContagem, 200);
let temporizadorAviso;
function aviso(mensagem) {
  const elemento = buscarElementoPorId("aviso");
  clearTimeout(temporizadorAviso);
  if (!mensagem) {
    elemento.classList.remove("visivel");
    return;
  }
  elemento.textContent = mensagem;
  elemento.classList.add("visivel");
  temporizadorAviso = setTimeout(() => elemento.classList.remove("visivel"), 3000);
}
async function api(acao, extra = {}) {
  const requisicao = geracao;
  const respostaHttp = await fetch("/api", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ acao, sala, jogador: id, nome, ...extra }),
  });
  const dadosResposta = await respostaHttp.json();
  if (requisicao !== geracao) return;
  if (!dadosResposta.ok) throw Error(dadosResposta.mensagem);
  if (dadosResposta.estado && acao !== "SAIR") {
    if (estado?.partida !== dadosResposta.estado.partida) selecionada = null;
    estado = dadosResposta.estado;
    fimDaContagem = performance.now() + (estado.tempoRestanteMs ?? 0);
    sala = estado.sala;
    sessionStorage.setItem("domino-sala", sala);
    sessionStorage.setItem("domino-nome", nome);
    desenhar();
  }
  return dadosResposta;
}
async function agir(acao, extra = {}) {
  if (ocupado) return;
  ocupado = true;
  geracao++;
  ultimoErroDaConsulta = "";
  try {
    const dadosResposta = await api(acao, extra);
    aviso(acao === "JOGAR" && dadosResposta.mensagem === "Jogada aceita" ? "" : dadosResposta.mensagem);
    return true;
  } catch (erro) {
    if (acao === "SAIR" && ["Sala inexistente", "Jogador não pertence à sala"].includes(erro.message))
      return true;
    aviso(erro.message);
  } finally {
    ocupado = false;
  }
}
buscarElementoPorId("form-criar").onsubmit = (evento) => {
  evento.preventDefault();
  if (ocupado) return;
  nome = buscarElementoPorId("nome").value.trim();
  if (!nome) return aviso("Informe seu nome");
  agir("CRIAR", { modo: modoEscolhido(), comCava: cavaEscolhida(), solo: soloEscolhido() });
};
buscarElementoPorId("form-entrar").onsubmit = (evento) => {
  evento.preventDefault();
  if (ocupado) return;
  nome = buscarElementoPorId("nome").value.trim();
  const codigo = buscarElementoPorId("codigo").value.trim().toUpperCase();
  if (!nome || !codigo) return aviso("Informe seu nome e o código da sala");
  agir("ENTRAR", { sala: codigo });
};
buscarElementoPorId("pronto").onclick = () => agir("PRONTO");
buscarElementoPorId("revanche").onclick = () => agir("REVANCHE", { operacao: String(estado.partida) });
buscarElementoPorId("comprar").onclick = () => agir("COMPRAR", { operacao: novoId() });
buscarElementoPorId("sair").onclick = async () => {
  if (!await agir("SAIR")) return;
  sessionStorage.removeItem("domino-sala");
  const endereco = new URL(location.href);
  endereco.searchParams.delete("sala");
  history.replaceState(null, "", endereco);
  sala = "";
  estado = null;
  selecionada = null;
  assinaturaMesa = "";
  buscarElementoPorId("mesa").replaceChildren();
  buscarElementoPorId("codigo").value = "";
  buscarElementoPorId("partida").hidden = true;
  buscarElementoPorId("acesso").hidden = false;
};
buscarElementoPorId("copiar").onclick = async () => {
  try {
    await navigator.clipboard.writeText(sala);
    aviso("Código copiado");
  } catch {
    const selecao = window.getSelection();
    selecao.selectAllChildren(buscarElementoPorId("sala"));
    aviso(
      document.execCommand("copy")
        ? "Código copiado"
        : `Código da sala: ${sala}`,
    );
  }
};
buscarElementoPorId("compartilhar").onclick = async () => {
  const link = new URL(location.href);
  link.searchParams.set("sala", sala);
  try {
    await navigator.clipboard.writeText(link.href);
    aviso("Link da sala copiado");
  } catch {
    window.prompt("Copie o link da sala", link.href);
  }
};
const pontosPorFace = [
  [],
  [5],
  [1, 9],
  [1, 5, 9],
  [1, 3, 7, 9],
  [1, 3, 5, 7, 9],
  [1, 3, 4, 6, 7, 9],
];
function criarElementoPeca(
  { a: ladoEsquerdoPeca, b: ladoDireitoPeca },
  classe = "",
  interativa = false,
) {
  const elemento = document.createElement(interativa ? "button" : "div");
  elemento.className = "peca " + classe;
  elemento.setAttribute(
    "aria-label",
    `${ladoEsquerdoPeca} e ${ladoDireitoPeca}`,
  );
  if (!interativa) elemento.setAttribute("role", "img");
  for (const valorMetade of [ladoEsquerdoPeca, ladoDireitoPeca]) {
    const face = document.createElement("span");
    face.className = "face";
    face.setAttribute("aria-hidden", "true");
    for (const posicao of pontosPorFace[valorMetade]) {
      const ponto = document.createElement("i");
      ponto.style.gridArea = `${Math.ceil(posicao / 3)} / ${((posicao - 1) % 3) + 1}`;
      face.append(ponto);
    }
    elemento.append(face);
  }
  return elemento;
}
buscarElementoPorId("marca-icone").append(criarElementoPeca({ a: 4, b: 3 }));

function desenharMesa() {
  const mesa = buscarElementoPorId("mesa");
  if (!estado || !mesa.clientWidth) {
    mesa.replaceChildren();
    return;
  }
  const abertura = estado.indiceAbertura ?? 0;
  const posicoes = disporPecas(estado.mesa, abertura);
  const unidade = mesa.clientWidth / UNIDADES_DO_FELTRO;
  mesa.style.setProperty("--unidade", unidade + "px");
  const pecas = estado.mesa.map((peca, indice) => {
    const { x, y, angulo } = posicoes[indice];
    const elemento = criarElementoPeca(peca);
    elemento.style.left = "calc(50% + " + x * unidade + "px)";
    elemento.style.top = "calc(50% + " + y * unidade + "px)";
    elemento.style.transform = "translate(-50%, -50%) rotate(" + angulo + "deg)";
    return elemento;
  });
  mesa.replaceChildren(...pecas);
}
let larguraMesa = 0;
let assinaturaMesa = "";
new ResizeObserver(([entrada]) => {
  if (entrada.contentRect.width !== larguraMesa) {
    larguraMesa = entrada.contentRect.width;
    desenharMesa();
  }
}).observe(buscarElementoPorId("mesa"));
function mostrarResultado(jogadores) {
  const painel = buscarElementoPorId("resultado-partida");
  const finalizada = estado.fase === "FINALIZADA";
  painel.hidden = !finalizada;
  buscarElementoPorId("turno").hidden = finalizada;
  if (!finalizada) return;

  const duplas = estado.modo === "DUPLAS";
  const terminouComVencedor = estado.vencedor >= 0;
  const meuLado = duplas ? estado.meuAssento % 2 : estado.meuAssento;
  const vitoria = terminouComVencedor && meuLado === estado.vencedor;
  const desfecho = terminouComVencedor ? (vitoria ? "vitoria" : "derrota") : "neutro";
  const titulo = terminouComVencedor ? (vitoria ? "Você venceu!" : "Você perdeu") :
    "Partida encerrada";
  const vencedor = duplas ? "Dupla " + (estado.vencedor === 0 ? "A" : "B")
    : jogadores.find((jogador) => jogador.assento === estado.vencedor)?.nome;
  const detalhe = terminouComVencedor ? vencedor + " venceu · " + estado.resultado : estado.resultado;
  const assinatura = estado.sala + ":" + estado.partida;
  if (painel.dataset.partida !== assinatura) {
    painel.dataset.partida = assinatura;
    painel.dataset.desfecho = desfecho;
    buscarElementoPorId("simbolo-resultado").textContent = { vitoria: "🏆", derrota: "✦", neutro: "◆" }[desfecho];
    buscarElementoPorId("titulo-resultado").textContent = titulo;
    buscarElementoPorId("detalhe-resultado").textContent = detalhe;
  }

  const revanche = buscarElementoPorId("revanche");
  revanche.hidden = !estado.revancheDisponivel;
  revanche.disabled = estado.revancheConfirmada;
  revanche.textContent = estado.revancheConfirmada ? "Revanche confirmada" : "Jogar de novo";
  const status = buscarElementoPorId("estado-revanche");
  let mensagem = "";
  if (!estado.revancheDisponivel) mensagem = "Um jogador saiu da sala.";
  else if (!estado.solo) mensagem = estado.confirmadosRevanche + " de " + estado.lugares + " confirmaram a revanche.";
  if (status.textContent !== mensagem) status.textContent = mensagem;
}

function desenhar() {
  buscarElementoPorId("acesso").hidden = true;
  buscarElementoPorId("partida").hidden = false;
  buscarElementoPorId("sala").textContent = sala;
  const duplas = estado.modo === "DUPLAS";
  const solo = estado.solo;
  const salaCheia = estado.jogadores.length >= estado.lugares;
  buscarElementoPorId("modo-partida").textContent = (solo ? "Solo · " : "") + modos[estado.modo] +
    (aceitaCava(estado.modo) ? (estado.comCava ? " · Com cava" : " · Sem cava") : "");
  buscarElementoPorId("identificacao-sala").hidden = solo;
  buscarElementoPorId("copiar").hidden = solo || salaCheia;
  buscarElementoPorId("compartilhar").hidden = solo || salaCheia;
  const jogadores = [...estado.jogadores].sort((a, b) => a.assento - b.assento);
  const painelPlacar = buscarElementoPorId("painel-placar");
  painelPlacar.hidden = estado.rodada === 0;
  buscarElementoPorId("rodada").textContent = "Rodada " + estado.rodada;
  const nomesPlacar = duplas ? ["Dupla A", "Dupla B"] : jogadores.map((jogador) => jogador.nome);
  buscarElementoPorId("placar").replaceChildren(...nomesPlacar.map((nome, indice) => {
    const item = document.createElement("div");
    const pontos = document.createElement("b");
    pontos.textContent = estado.pontos[indice];
    item.append(nome, pontos);
    return item;
  }));
  const jogadorDaVez = jogadores.find((jogador) => jogador.assento === estado.vez);
  buscarElementoPorId("jogadores").replaceChildren(...jogadores.map((jogador) => {
    const elemento = document.createElement("div");
    elemento.className = estado.fase === "JOGANDO" && jogador.assento === estado.vez ? "jogador ativo" : "jogador";
    const nome = document.createElement("strong");
    nome.textContent = jogador.nome;
    const detalhe = document.createElement("small");
    const equipe = duplas && jogador.assento >= 0 ? ["Dupla " + (jogador.assento % 2 ? "B" : "A")] : [];
    const situacao = estado.fase === "AGUARDANDO"
      ? (jogador.pronto ? "Pronto" : "Aguardando")
      : (jogador.quantidade === 1 ? "1 peça" : jogador.quantidade + " peças");
    detalhe.textContent = [...equipe, situacao, ...(!jogador.conectado ? ["Desconectado"] : [])].join(" · ");
    elemento.append(nome, detalhe);
    return elemento;
  }));
  const assinatura = estado.indiceAbertura + ":" +
    estado.mesa.map((peca) => [peca.a, peca.b].join("-")).join(",");
  if (assinatura !== assinaturaMesa) {
    assinaturaMesa = assinatura;
    desenharMesa();
  }
  buscarElementoPorId("pontas").textContent = estado.mesa.length
    ? `Pontas: ${estado.esquerda} e ${estado.direita}`
    : "";
  buscarElementoPorId("mesa-vazia").hidden = estado.mesa.length > 0;
  const contadorCava = buscarElementoPorId("contador-cava");
  contadorCava.hidden = !estado.comCava;
  contadorCava.textContent = "Cava: " + estado.cavaRestante;
  const jogadorLocal =
    estado.meuAssento >= 0
      ? estado.jogadores.find(
          (jogador) => jogador.assento === estado.meuAssento,
        )
      : estado.jogadores.find(
          (jogador) => jogador.mao && jogador.nome === nome,
        );
  buscarElementoPorId("nome-jogador").textContent = "Suas peças";
  if (selecionada && !jogadorLocal?.mao?.some(
    (peca) => peca.a === selecionada.a && peca.b === selecionada.b,
  )) selecionada = null;
  const mao = buscarElementoPorId("mao");
  const pecasExistentes = new Map(
    Array.from(mao.children, (elemento) => [elemento.dataset.peca, elemento]),
  );
  const possibilidades = estado.possibilidades || [];
  const elementosDaMao = [];
  for (const peca of jogadorLocal?.mao || []) {
    const chave = `${peca.a}-${peca.b}`;
    const podeJogarPeca = possibilidades.some(
      (jogadaPossivel) =>
        jogadaPossivel.a === peca.a && jogadaPossivel.b === peca.b,
    );
    const elemento =
      pecasExistentes.get(chave) || criarElementoPeca(peca, "", true);
    elemento.dataset.peca = chave;
    elemento.className =
      "peca vertical " +
      (podeJogarPeca ? "" : "impossivel ") +
      (selecionada?.a === peca.a && selecionada?.b === peca.b
        ? "selecionada"
        : "");
    elemento.disabled = !podeJogarPeca;
    elemento.setAttribute("aria-pressed", String(selecionada?.a === peca.a && selecionada?.b === peca.b));
    elemento.onclick = () => {
      selecionada = peca;
      desenhar();
    };
    elementosDaMao.push(elemento);
  }
  if (
    mao.children.length !== elementosDaMao.length ||
    elementosDaMao.some((elemento, indice) => mao.children[indice] !== elemento)
  ) {
    mao.replaceChildren(...elementosDaMao);
  }
  mostrarResultado(jogadores);
  const mensagemVez = estado.fase === "FINALIZADA"
    ? ""
    : estado.fase === "PAUSADA"
      ? "Aguardando reconexão…"
      : estado.fase === "AGUARDANDO"
        ? jogadores.length === estado.lugares
          ? "Aguardando todos confirmarem"
          : jogadores.length + " de " + estado.lugares + " jogadores na sala"
        : estado.podeComprar
          ? "Sua vez. Compre uma peça da cava."
          : estado.vez === estado.meuAssento
            ? "Sua vez. Escolha uma peça."
            : "Vez de " + jogadorDaVez?.nome;
  atualizarContagem();
  const indicadorVez = buscarElementoPorId("vez");
  if (indicadorVez.textContent !== mensagemVez) indicadorVez.textContent = mensagemVez;
  const pronto = buscarElementoPorId("pronto");
  pronto.hidden = estado.fase !== "AGUARDANDO";
  pronto.disabled = Boolean(jogadorLocal?.pronto);
  pronto.textContent = jogadorLocal?.pronto ? "Pronto" : "Estou pronto";
  buscarElementoPorId("comprar").hidden = !estado.podeComprar;
  for (const lado of ["esquerda", "direita"]) {
    const botaoLado = buscarElementoPorId(lado);
    botaoLado.hidden =
      estado.fase !== "JOGANDO" || estado.vez !== estado.meuAssento || estado.podeComprar ||
      (estado.mesa.length === 0 && lado === "esquerda");
    botaoLado.textContent = estado.mesa.length === 0 ? "Abrir mesa"
      : lado === "esquerda" ? "Jogar à esquerda" : "Jogar à direita";
    const jogadaDaPecaSelecionada = possibilidades.find(
      (jogadaPossivel) =>
        selecionada &&
        jogadaPossivel.a === selecionada.a &&
        jogadaPossivel.b === selecionada.b,
    );
    botaoLado.disabled =
      !jogadaDaPecaSelecionada ||
      !jogadaDaPecaSelecionada.lados.includes(lado.toUpperCase());
  }
  buscarElementoPorId("eventos").replaceChildren(
    ...estado.eventos
      .slice(-15)
      .reverse()
      .map((evento) => {
        const itemHistorico = document.createElement("li");
        itemHistorico.textContent = evento;
        return itemHistorico;
      }),
  );
}
for (const lado of ["esquerda", "direita"])
  buscarElementoPorId(lado).onclick = async () => {
    if (!selecionada || ocupado) return;
    const pecaSelecionada = selecionada;
    const sucesso = await agir("JOGAR", {
      a: pecaSelecionada.a,
      b: pecaSelecionada.b,
      lado: lado.toUpperCase(),
      operacao: novoId(),
    });
    if (sucesso && selecionada === pecaSelecionada) {
      selecionada = null;
      desenhar();
    }
  };
if (sala && nome) agir("ENTRAR");
let consultando = false;
setInterval(async () => {
  if (!sala || ocupado || consultando) return;
  const requisicao = geracao;
  consultando = true;
  try {
    await api(estado ? "ESTADO" : "ENTRAR");
    if (requisicao === geracao) ultimoErroDaConsulta = "";
  } catch (erro) {
    if (requisicao !== geracao) return;
    if (erro.message !== ultimoErroDaConsulta) {
      ultimoErroDaConsulta = erro.message;
      aviso(erro.message);
    }
    if (!estado && erro.message === "Sala inexistente") {
      sala = "";
      sessionStorage.removeItem("domino-sala");
    }
  } finally {
    consultando = false;
  }
}, 900);
