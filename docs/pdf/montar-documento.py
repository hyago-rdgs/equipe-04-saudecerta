"""Monta o documento da entrega final (HTML -> PDF) a partir dos Markdown do repositorio.

Os Markdown continuam sendo a fonte da verdade: este script so os junta, na ordem
de leitura, com capa e sumario. Markdown e diagramas Mermaid sao desenhados pelo
navegador (marked + mermaid, via CDN), e o PDF e impresso pelo Edge/Chrome headless.

Uso (na raiz do repositorio):
    python docs/pdf/montar-documento.py            # gera docs/pdf/entrega-final.html e docs/entrega-final-saudecerta.pdf
"""
import json
import pathlib
import shutil
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[2]
SAIDA_HTML = RAIZ / "docs" / "pdf" / "entrega-final.html"
SAIDA_PDF = RAIZ / "docs" / "entrega-final-saudecerta.pdf"

APRESENTACAO = """# Apresentação da entrega

Este documento consolida a **entrega final do estudo de caso SaúdeCerta** (Projeto Final, missões PF-1 a PF-4). O sistema evoluiu de um monólito modular para uma **arquitetura baseada em serviços**:

- o módulo de auditoria foi **extraído como serviço**, com processo, banco e API REST próprios;
- os eventos de auditoria, inclusive cada acesso ao prontuário, passaram a ser entregues de forma **assíncrona**, por uma caixa de saída transacional com nova tentativa;
- a ferramenta de observação das camadas (Raio-X) virou um **componente reutilizável** versionado, usado pelos dois processos.

| Item pedido | Onde está | Capítulo |
|---|---|---|
| Extração de um serviço com API própria | `servico-auditoria/` | 1, 2 (ADR 0013), 6 |
| Componentes reutilizáveis e injeção de dependências | `componentes/raiox-spring-boot-starter/`, portas e adaptadores do módulo `auditoria` | 1 (§5), 2 (ADR 0014), 5 |
| Recurso arquitetural em funcionamento | Auditoria assíncrona de acesso ao prontuário | 2 (ADR 0012), 3 |
| Documentação consolidada e coerente com o código | `docs/` | 1, 4, apêndice |
| Apresentação e defesa das decisões | `docs/defesa.md` | 7 |

**Código:** branch `PF-entregas-1-a-4`, pronta para merge na `main`. `mvn install` na raiz compila e roda **96 testes, todos verdes**: 5 do componente, 8 do serviço e 83 do monólito, incluindo as 12 regras de arquitetura do `ArquiteturaTest`.

**Como rodar os dois processos:**

```
mvn install
java -jar servico-auditoria/target/servico-auditoria-1.0.0.jar                         # porta 8081
java -jar monolito/target/saudecerta-1.0.0.jar --saudecerta.auditoria.destino=remoto   # porta 8080
```

Os capítulos a seguir são os próprios documentos do repositório, reunidos na ordem de leitura. O que está aqui é o que está no código.
"""

# (arquivo, titulo do capitulo no sumario). O primeiro "# " de cada arquivo vira o titulo do capitulo.
CAPITULOS = [
    ("docs/arquitetura.md", None),
    ("docs/adr/0012-auditoria-assincrona-caixa-de-saida.md", "Decisões do Projeto Final"),
    ("docs/adr/0013-extracao-do-servico-de-auditoria.md", None),
    ("docs/adr/0014-raiox-componente-reutilizavel.md", None),
    ("docs/medicoes-raio-x.md", None),
    ("docs/rastreabilidade.md", None),
    ("componentes/raiox-spring-boot-starter/README.md", None),
    ("servico-auditoria/README.md", None),
    ("docs/defesa.md", None),
    ("docs/README.md", "Apêndice"),
]

MODELO = """<!DOCTYPE html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<title>SaúdeCerta — Entrega final (Projeto Final)</title>
<style>
  @page { size: A4; margin: 18mm 16mm 18mm 16mm;
          @bottom-right { content: counter(page); font: 9pt "Segoe UI", sans-serif; color: #667; }
          @bottom-left { content: "SaúdeCerta · Entrega final · Equipe 04"; font: 9pt "Segoe UI", sans-serif; color: #667; } }
  @page :first { @bottom-right { content: none; } @bottom-left { content: none; } }
  :root { --azul: #1f4e79; --azul-claro: #e8f0f8; --borda: #c8d3de; --texto: #1d232a; }
  * { box-sizing: border-box; }
  body { font: 10.2pt/1.5 "Segoe UI", "Helvetica Neue", Arial, sans-serif; color: var(--texto); margin: 0; }
  .capa { height: 255mm; display: flex; flex-direction: column; justify-content: space-between; padding: 30mm 6mm 10mm; break-after: page; }
  .capa .faixa { width: 60px; height: 6px; background: var(--azul); margin-bottom: 18px; }
  .capa h1 { font-size: 30pt; line-height: 1.15; margin: 0 0 10px; color: var(--azul); border: none; }
  .capa .sub { font-size: 14pt; color: #3a4652; margin: 0; }
  .capa table { border: none; font-size: 10.5pt; }
  .capa td { border: none; padding: 3px 14px 3px 0; vertical-align: top; }
  .capa td:first-child { color: #667; white-space: nowrap; }
  nav.sumario { break-after: page; }
  nav.sumario h2 { color: var(--azul); }
  nav.sumario ol { padding-left: 0; list-style: none; counter-reset: cap; }
  nav.sumario li { padding: 5px 0; border-bottom: 1px dotted var(--borda); }
  nav.sumario li .num { display: inline-block; width: 2.2em; color: var(--azul); font-weight: 600; }
  nav.sumario li.grupo { border: none; padding-top: 12px; font-weight: 600; color: #3a4652; }
  section.capitulo { break-before: page; }
  section.capitulo.continua { break-before: page; }
  h1 { font-size: 19pt; color: var(--azul); border-bottom: 2px solid var(--azul); padding-bottom: 4px; margin: 0 0 12px; }
  h1 .num { color: #8aa4bf; margin-right: 8px; }
  h2 { font-size: 13.5pt; color: var(--azul); margin: 20px 0 8px; break-after: avoid; }
  h3 { font-size: 11.5pt; margin: 16px 0 6px; break-after: avoid; }
  h4 { font-size: 10.5pt; margin: 12px 0 4px; }
  p, li { orphans: 3; widows: 3; }
  a { color: var(--azul); text-decoration: none; }
  table { border-collapse: collapse; width: 100%; margin: 8px 0 12px; font-size: 8.9pt; break-inside: auto; }
  tr { break-inside: avoid; }
  th { background: var(--azul-claro); text-align: left; }
  th, td { border: 1px solid var(--borda); padding: 4px 6px; vertical-align: top; }
  code { font: 8.6pt Consolas, "Cascadia Mono", monospace; background: #f2f4f7; padding: 0 3px; border-radius: 2px; }
  pre { background: #f6f8fa; border: 1px solid #e1e6ec; padding: 8px 10px; font-size: 8.4pt; white-space: pre-wrap; break-inside: avoid; }
  pre code { background: none; padding: 0; }
  blockquote { margin: 8px 0; padding: 6px 12px; border-left: 4px solid var(--azul); background: #f4f7fb; color: #2b3540; }
  .mermaid { text-align: center; margin: 10px 0 14px; break-inside: avoid; }
  .mermaid svg { height: auto; max-height: 215mm; }
  hr { border: none; border-top: 1px solid var(--borda); margin: 16px 0; }
</style>
</head>
<body>
<div class="capa">
  <div>
    <div class="faixa"></div>
    <h1>SaúdeCerta<br>Entrega final do estudo de caso</h1>
    <p class="sub">Evolução para arquitetura baseada em serviços: serviço de auditoria extraído, auditoria assíncrona e componente reutilizável. Documentação arquitetural consolidada e defesa das decisões.</p>
  </div>
  <table>
    <tr><td>Instituição</td><td>IFPA · Tecnologia em Análise e Desenvolvimento de Sistemas</td></tr>
    <tr><td>Disciplina</td><td>Desenvolvimento de Aplicações Multicamadas · 2026.2</td></tr>
    <tr><td>Docente</td><td>Prof. Márcio Goes</td></tr>
    <tr><td>Equipe 04</td><td>Hyago Fernando F. Rodrigues · João Pedro Oliveira · Luiz Flávio de Oliveira Pinto</td></tr>
    <tr><td>Entrega</td><td>Projeto Final (PF-1 a PF-4) · branch <code>PF-entregas-1-a-4</code></td></tr>
    <tr><td>Data</td><td>22 de dezembro de 2026</td></tr>
  </table>
</div>
<nav class="sumario"><h2>Sumário</h2><ol id="sumario"></ol></nav>
<main id="conteudo"></main>
<script>window.CAPITULOS = __CAPITULOS__;</script>
<script src="https://cdn.jsdelivr.net/npm/marked@14/marked.min.js"></script>
<script src="https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.min.js"></script>
<script>
(async () => {
  mermaid.initialize({ startOnLoad: false, theme: 'neutral', flowchart: { useMaxWidth: true, htmlLabels: true } });
  const conteudo = document.getElementById('conteudo');
  const sumario = document.getElementById('sumario');
  let numero = 0;
  for (const cap of window.CAPITULOS) {
    if (cap.grupo) {
      const li = document.createElement('li'); li.className = 'grupo'; li.textContent = cap.grupo; sumario.appendChild(li);
    }
    const sec = document.createElement('section');
    sec.className = 'capitulo';
    sec.innerHTML = marked.parse(cap.markdown, { gfm: true });
    const h1 = sec.querySelector('h1');
    const rotulo = cap.apresentacao ? '' : String(++numero);
    if (h1 && rotulo) h1.insertAdjacentHTML('afterbegin', `<span class="num">${rotulo}</span>`);
    const li = document.createElement('li');
    li.innerHTML = `<span class="num">${rotulo}</span>${h1 ? h1.textContent.replace(/^\\d+/, '') : ''}`;
    sumario.appendChild(li);
    sec.querySelectorAll('pre code.language-mermaid').forEach((bloco) => {
      const div = document.createElement('div'); div.className = 'mermaid'; div.textContent = bloco.textContent;
      bloco.parentElement.replaceWith(div);
    });
    conteudo.appendChild(sec);
  }
  await mermaid.run({ querySelector: '.mermaid' });
  document.body.dataset.pronto = 'sim';
})();
</script>
</body>
</html>
"""


def navegador():
    for candidato in [
        r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
        r"C:\Program Files\Google\Chrome\Application\chrome.exe",
        shutil.which("chromium") or "", shutil.which("google-chrome") or "", shutil.which("msedge") or "",
    ]:
        if candidato and pathlib.Path(candidato).exists():
            return candidato
    sys.exit("Edge ou Chrome nao encontrado: abra docs/pdf/entrega-final.html e imprima como PDF.")


def main():
    capitulos = [{"markdown": APRESENTACAO, "apresentacao": True}]
    for arquivo, grupo in CAPITULOS:
        texto = (RAIZ / arquivo).read_text(encoding="utf-8")
        capitulo = {"markdown": texto}
        if grupo:
            capitulo["grupo"] = grupo
        capitulos.append(capitulo)
    pagina = MODELO.replace("__CAPITULOS__", json.dumps(capitulos, ensure_ascii=False).replace("</", "<\\/"))
    SAIDA_HTML.write_text(pagina, encoding="utf-8")
    print("HTML:", SAIDA_HTML)

    subprocess.run([
        navegador(), "--headless=new", "--disable-gpu", "--no-pdf-header-footer",
        "--virtual-time-budget=30000", "--run-all-compositor-stages-before-draw",
        f"--print-to-pdf={SAIDA_PDF}", SAIDA_HTML.as_uri(),
    ], check=True, capture_output=True)
    print("PDF: ", SAIDA_PDF)


if __name__ == "__main__":
    main()
