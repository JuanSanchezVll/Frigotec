import { useEffect, useState } from 'react';
import { listarDocumentosDoEquipamento, urlDoArquivo } from '../../../entities/anexo';

/**
 * ViewModel dos documentos da garantia: busca a nota fiscal que o cliente enviou no cadastro do equipamento
 * (GET /equipamentos/{id}/documentos) e baixa cada arquivo como blob, pois o conteúdo exige o token JWT.
 * Retorna { documentos, carregando }; cada documento ganha "src" (endereço blob:) e "imagem" (true p/ JPG/PNG).
 */
export function useDocumentosGarantia(equipamentoUsuarioId, aberto) {
    const [estado, setEstado] = useState({ chave: null, documentos: [] });
    useEffect(() => {
        if (!aberto || !equipamentoUsuarioId) return undefined;
        let ativo = true;
        const urls = [];
        listarDocumentosDoEquipamento(equipamentoUsuarioId)
            .then((lista) => Promise.all(lista.map((d) => urlDoArquivo(d).then((src) => { urls.push(src); return { ...d, src, imagem: d.tipoConteudo?.startsWith('image/') }; }))))
            .catch(() => [])
            .then((documentos) => { if (ativo) setEstado({ chave: equipamentoUsuarioId, documentos }); });
        return () => { ativo = false; urls.forEach((u) => URL.revokeObjectURL(u)); };
    }, [equipamentoUsuarioId, aberto]);
    const carregando = aberto && !!equipamentoUsuarioId && estado.chave !== equipamentoUsuarioId;
    return { documentos: estado.documentos, carregando };
}
