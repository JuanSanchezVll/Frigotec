import axios from "axios"

// ViaCEP é um serviço público externo: não usa o cliente "http" (sem baseURL e sem token JWT).
/** GET viacep.com.br/ws/{cep}/json -> { rua, bairro, cidade, estado } ou null se o CEP não existe. */
export async function buscarEnderecoPorCep(cep) {
    const { data } = await axios.get(`https://viacep.com.br/ws/${cep}/json/`)
    if (data.erro) return null
    return { rua: data.logradouro ?? "", bairro: data.bairro ?? "", cidade: data.localidade ?? "", estado: data.uf ?? "" }
}
