"""Divide as classes de teste entre as máquinas de scripts/suite-gcp.sh e resume os relatórios.

Uso: suite-gcp.py dividir <código> <partes> <resultados>
     suite-gcp.py resumir <código> <partes> <resultados> <US$/hora> <segundos> <commit>
"""
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

# os mesmos nomes que o surefire executa por padrão
NOME = re.compile(r'^(Test.*|.*Test|.*Tests|.*TestCase)\.java$')
TESTE = re.compile(r'@(?:org\.junit[\w.]*\.)?(Test|ParameterizedTest|RepeatedTest|TestFactory|TestTemplate)\b')
PESO_PADRAO = 1.0


def classes(codigo):
    """Nomes completos das classes de teste que o `mvn test` tem de rodar."""
    achadas = set()
    for arquivo in pathlib.Path(codigo).glob('axonbase-*/src/test/java/**/*.java'):
        texto = arquivo.read_text(encoding='utf-8')
        abstrata = re.search(r'\babstract\s+class\s+' + arquivo.stem + r'\b', texto)
        if NOME.match(arquivo.name) and TESTE.search(texto) and not abstrata:
            relativo = arquivo.as_posix().split('/src/test/java/')[1]
            achadas.add(relativo[:-len('.java')].replace('/', '.'))
    return achadas


def pesos(codigo):
    arquivo = pathlib.Path(codigo) / 'scripts' / 'testes-pesos.tsv'
    tabela = {}
    for linha in arquivo.read_text(encoding='utf-8').splitlines():
        if linha and not linha.startswith('#'):
            classe, segundos = linha.split('\t')
            tabela[classe] = float(segundos)
    return tabela


def dividir(codigo, partes, resultados):
    """A classe mais demorada vai primeiro, sempre para a máquina com menos tempo previsto."""
    tabela = pesos(codigo)
    cargas = [0.0] * partes
    listas = [[] for _ in range(partes)]
    for classe in sorted(classes(codigo), key=lambda c: (-tabela.get(c, PESO_PADRAO), c)):
        menor = cargas.index(min(cargas))
        cargas[menor] += tabela.get(classe, PESO_PADRAO)
        listas[menor].append(classe)
    for numero, lista in enumerate(listas, 1):
        linhas = ''.join(c.replace('.', '/') + '.java\n' for c in sorted(lista))
        (pathlib.Path(resultados) / f'parte-{numero}.txt').write_text(linhas, encoding='utf-8')
        print(f'parte {numero}: {len(lista)} classes, {cargas[numero - 1]:.0f} s previstos em série')


def ler(caminho, padrao=''):
    return caminho.read_text().strip() if caminho.exists() else padrao


def resumir(codigo, partes, resultados, preco, segundos, commit):
    raiz = pathlib.Path(resultados)
    esperadas = classes(codigo)
    rodadas, defeitos, problemas = set(), [], []
    total = {'tests': 0, 'failures': 0, 'errors': 0, 'skipped': 0}
    horas = 0.0
    print(f'suíte completa do commit {commit}')
    for numero in range(1, partes + 1):
        pasta = raiz / f'maquina-{numero}'
        da_parte = {k: 0 for k in total}
        minhas = set()
        for relatorio in pasta.glob('axonbase/*/target/surefire-reports/TEST-*.xml'):
            suite = ET.parse(relatorio).getroot()
            classe = relatorio.name[len('TEST-'):-len('.xml')].split('$')[0]
            minhas.add(classe)
            for chave in da_parte:
                da_parte[chave] += int(suite.get(chave, '0'))
            for caso in suite.iter('testcase'):
                for tipo in ('failure', 'error'):
                    for falha in caso.findall(tipo):
                        mensagem = (falha.get('message') or falha.get('type') or '').replace('\n', ' ')
                        defeitos.append(f'máquina {numero}: {classe}.{caso.get("name")}: {mensagem[:300]}')
        rodadas |= minhas
        for chave in total:
            total[chave] += da_parte[chave]
        rc = ler(pasta / 'rc', 'sem código')
        inicio, fim = ler(pasta / 'inicio'), ler(pasta / 'fim')
        duracao = int(fim) - int(inicio) if inicio and fim else 0
        horas += duracao / 3600
        if rc != '0':
            problemas.append(f'máquina {numero}: o Maven terminou com {rc} (veja {pasta}/test.log e build.log)')
        pedidas = {linha[:-len('.java')].replace('/', '.') for linha in ler(raiz / f'parte-{numero}.txt').split()}
        print(f'máquina {numero}: {len(minhas)}/{len(pedidas)} classes, {da_parte["tests"]} testes, '
              f'{da_parte["failures"]} falhas, {da_parte["errors"]} erros, {da_parte["skipped"]} pulados, '
              f'{duracao // 60} min {duracao % 60} s')
    faltando = sorted(esperadas - rodadas)
    print(f'total: {len(rodadas & esperadas)}/{len(esperadas)} classes, {total["tests"]} testes, '
          f'{total["failures"]} falhas, {total["errors"]} erros, {total["skipped"]} pulados')
    print(f'duração: {segundos // 60} min {segundos % 60} s; custo estimado das máquinas: US$ {horas * preco:.2f}')
    for linha in problemas + defeitos:
        print(linha)
    for classe in faltando:
        print(f'NÃO RODOU: {classe}')
    return 1 if problemas or defeitos or faltando or total['failures'] or total['errors'] else 0


if __name__ == '__main__':
    acao, codigo_fonte, quantas, saida = sys.argv[1], sys.argv[2], int(sys.argv[3]), sys.argv[4]
    if acao == 'dividir':
        dividir(codigo_fonte, quantas, saida)
    else:
        sys.exit(resumir(codigo_fonte, quantas, saida, float(sys.argv[5]), int(sys.argv[6]), sys.argv[7]))
