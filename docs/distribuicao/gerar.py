"""Gera o Documento de Distribuição de Tarefas da 2ª unidade (DOC-05).

Preenche o template do Classroom (template-classroom.docx) com o conteúdo de conteudo.py, sem mudar o
cabeçalho, o rodapé, as margens nem a fonte, e converte para PDF com o LibreOffice.

    python3 gerar.py

Saída nesta pasta: Distribuicao_de_Tarefas_U2.docx e Distribuicao_de_Tarefas_U2.pdf.
"""

import re
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path
from xml.sax.saxutils import escape

from conteudo import ALUNOS, SUBTITULO, TITULO

AQUI = Path(__file__).resolve().parent
TEMPLATE = AQUI / "template-classroom.docx"
SAIDA = AQUI / "Distribuicao_de_Tarefas_U2.docx"
SEPARADOR = "=" * 76


def run(texto, negrito=False, tamanho=None):
    props = ""
    if negrito:
        props += '<w:b w:val="1"/><w:bCs w:val="1"/>'
    if tamanho:
        props += f'<w:sz w:val="{tamanho}"/><w:szCs w:val="{tamanho}"/>'
    return f'<w:r><w:rPr>{props}</w:rPr><w:t xml:space="preserve">{escape(texto)}</w:t></w:r>'


def par(*runs, centro=False, recuo=None, deslocamento=None, depois=None, manter_proximo=False):
    ppr = ""
    if manter_proximo:
        ppr += "<w:keepNext/>"
    if depois is not None:
        ppr += f'<w:spacing w:after="{depois}"/>'
    if recuo is not None:
        if deslocamento:
            ppr += f'<w:ind w:left="{recuo}" w:hanging="{deslocamento}"/>'
        else:
            ppr += f'<w:ind w:firstLine="{recuo}"/>'
    if centro:
        ppr += '<w:jc w:val="center"/>'
    return f"<w:p><w:pPr>{ppr}</w:pPr>{''.join(runs)}</w:p>"


def vazio():
    return par()


def corpo():
    ps = [
        vazio(),
        par(run(TITULO, negrito=True, tamanho=28), centro=True),
        par(run(SUBTITULO, tamanho=20), centro=True),
        vazio(),
    ]
    for i, aluno in enumerate(ALUNOS, start=1):
        ps += [
            par(run(SEPARADOR), centro=True),
            vazio(),
            par(run(f"Aluno {i:02d}", negrito=True), manter_proximo=True),
            par(run("Matricula: "), run(aluno["matricula"]), recuo=720),
            par(run("Nome: "), run(aluno["nome"]), recuo=720),
            vazio(),
        ]
        for projeto in aluno["projetos"]:
            ps += [
                par(run(projeto["nome"], negrito=True), manter_proximo=True),
                par(run("Objetivo: ", negrito=True), run(projeto["objetivo"]), recuo=720, manter_proximo=True),
                par(run("Funcionalidades:", negrito=True), recuo=720, depois=0, manter_proximo=True),
            ]
            for item in projeto["funcionalidades"]:
                ps.append(par(run("•\t" + item), recuo=1440, deslocamento=360, depois=0, manter_proximo=True))
            ps += [
                par(depois=0, manter_proximo=True),
                par(run("Link do Repositório: ", negrito=True), run(projeto["repo"], tamanho=20), recuo=720),
                vazio(),
            ]
    ps.append(par(run(SEPARADOR), centro=True))
    return "".join(ps)


def gerar_docx():
    with zipfile.ZipFile(TEMPLATE) as zin:
        documento = zin.read("word/document.xml").decode("utf-8")
        inicio = documento.index("<w:body>") + len("<w:body>")
        fim = documento.index("<w:sectPr>")
        documento = documento[:inicio] + corpo() + documento[fim:]
        with zipfile.ZipFile(SAIDA, "w", zipfile.ZIP_DEFLATED) as zout:
            for item in zin.infolist():
                dados = zin.read(item.filename)
                if item.filename == "word/document.xml":
                    dados = documento.encode("utf-8")
                zout.writestr(item, dados)


def gerar_pdf():
    # Perfil próprio do LibreOffice: não depende de uma instância já aberta na máquina.
    with tempfile.TemporaryDirectory() as perfil:
        subprocess.run(
            [
                shutil.which("soffice") or "soffice",
                f"-env:UserInstallation=file://{perfil}",
                "--headless",
                "--convert-to",
                "pdf",
                "--outdir",
                str(AQUI),
                str(SAIDA),
            ],
            check=True,
            capture_output=True,
        )


if __name__ == "__main__":
    gerar_docx()
    gerar_pdf()
    pendentes = re.findall(r"PREENCHER", (AQUI / "conteudo.py").read_text(encoding="utf-8"))
    print(f"gerado: {SAIDA.name} e {SAIDA.with_suffix('.pdf').name}")
    if pendentes:
        print(f"atenção: {len(pendentes)} campo(s) PREENCHER em conteudo.py")
