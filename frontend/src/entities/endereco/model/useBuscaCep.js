import { useEffect, useRef, useState } from "react"
import { buscarEnderecoPorCep } from "../api/cepApi"

/**
 * ViewModel da busca de endereço: quando o CEP digitado completa 8 dígitos, consulta o ViaCEP
 * e entrega o endereço em onEncontrado({ rua, cidade, estado, bairro }).
 * Retorna { buscando, erroCep } para a view.
 */
export function useBuscaCep(cep, onEncontrado) {
    const [resultado, setResultado] = useState({ cep: "", erro: "" }) // resposta já concluída para um CEP
    const callback = useRef(onEncontrado)
    useEffect(() => { callback.current = onEncontrado })
    const digitos = (cep ?? "").replace(/\D/g, "")

    useEffect(() => {
        if (digitos.length !== 8) return
        let cancelado = false
        buscarEnderecoPorCep(digitos)
            .then((endereco) => {
                if (cancelado) return
                if (endereco) callback.current(endereco)
                setResultado({ cep: digitos, erro: endereco ? "" : "CEP não encontrado." })
            })
            .catch(() => !cancelado && setResultado({ cep: digitos, erro: "Não foi possível buscar o CEP. Preencha o endereço manualmente." }))
        return () => { cancelado = true }
    }, [digitos])

    const concluido = resultado.cep === digitos
    return { buscando: digitos.length === 8 && !concluido, erroCep: concluido ? resultado.erro : "" }
}
