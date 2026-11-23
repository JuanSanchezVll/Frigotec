import { FileText } from 'lucide-react';

/** Nota fiscal enviada pelo cliente: imagem com zoom ou PDF incorporado. Sem arquivo, avisa o técnico. */
export function NotaFiscal({ documentos, carregando, zoom = 1 }) {
    if (carregando) return <p className="rounded-md border border-borda bg-superficie p-6 texto-pequeno text-texto-secundario">Carregando nota fiscal…</p>;
    if (documentos.length === 0) return (<div className="flex flex-col items-center gap-2 rounded-md border border-dashed border-borda-campo bg-superficie p-6 text-center">
      <FileText size={28} aria-hidden className="text-texto-secundario"/>
      <p className="texto-pequeno font-semibold">O cliente não enviou nota fiscal.</p>
      <p className="texto-legenda text-texto-secundario">Sem o documento não dá para conferir a garantia; considere recusar.</p>
    </div>);
    return (<div className="space-y-3">
      {documentos.map((d) => (<div key={d.id} className="overflow-auto rounded-md border border-borda bg-superficie p-3" style={{ maxHeight: 360 }}>
        {d.imagem
            ? <img src={d.src} alt={`Nota fiscal ${d.nome}`} style={{ width: `${zoom * 100}%`, maxWidth: 'none' }} className="transition-all duration-300"/>
            : <><iframe src={d.src} title={`Nota fiscal ${d.nome}`} className="h-80 w-full rounded-sm bg-fundo"/><a href={d.src} target="_blank" rel="noopener noreferrer" className="mt-2 block texto-pequeno font-semibold text-primaria hover:underline">Abrir {d.nome} em outra aba</a></>}
      </div>))}
    </div>);
}
