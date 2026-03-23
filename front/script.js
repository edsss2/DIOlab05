document.addEventListener("DOMContentLoaded", function() {
    // Define a data padrão para o campo de data (hoje)
    const hoje = new Date();
    const dataFormatada = hoje.toISOString().split('T')[0];
    document.getElementById('dataVencimento').value = dataFormatada;
    
    // 1. Usa o ID exato do seu HTML para ESCONDER o botão de validação ao carregar a tela
    const btnValidar = document.getElementById('btn-validar-codigo');
    if (btnValidar) btnValidar.style.display = 'none';
});

async function gerarCodigoBarras() {
    // Obter os valores dos campos
    const dataVencimento = document.getElementById('dataVencimento').value;
    const valor = document.getElementById('valor').value;
    
    // Validar os campos
    if (!dataVencimento || !valor) {
        alert('Por favor, preencha todos os campos.');
        return;
    }
    
    // Mostrar o loader, desabilitar o botão de gerar e ESCONDER o botão de validar
    document.getElementById('loader').style.display = 'block';
    document.getElementById('resultContent').style.display = 'none';
    document.getElementById('gerarButton').disabled = true;
    
    const btnValidar = document.getElementById('btn-validar-codigo');
    if (btnValidar) btnValidar.style.display = 'none';
    
    try {
        // Chamar a API Java (Porta 7071)
        const response = await fetch('http://localhost:7071/api/barcode-generate', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify({
                dataVencimento: dataVencimento,
                valor: parseFloat(valor)
            })
        });
        
        if (!response.ok) {
            throw new Error(`Erro: ${response.status}`);
        }
        
        const data = await response.json();
        
        // Exibir o código de barras e a imagem Base64 gerada pelo ZXing
        document.getElementById('barcodeImage').src = `data:image/png;base64,${data.imagemBase64}`;
        document.getElementById('barcodeText').textContent = data.barcode;
        
        // 2. MOSTRA O RESULTADO E REVELA O BOTÃO DE VALIDAÇÃO
        document.getElementById('resultContent').style.display = 'block';
        if (btnValidar) btnValidar.style.display = 'inline-block'; 
        
    } catch (error) {
        console.error('Erro ao gerar o código de barras:', error);
        alert('Erro ao gerar o código de barras. Verifique o console para mais detalhes.');
    } finally {
        // Ocultar o loader e habilitar o botão
        document.getElementById('loader').style.display = 'none';
        document.getElementById('gerarButton').disabled = false;
    }
}

// Função para validar o código de barras
async function validarCodigo() {
    const barcode = document.getElementById('barcodeText').innerText;
    
    if (!barcode) {
        alert('Nenhum código de barras para validar.');
        return;
    }
    
    try {
        // Chamar a API Java (Porta 7071)
        const response = await fetch('http://localhost:7071/api/barcode-validate', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            body: JSON.stringify({ barcode })
        });
        
        const result = await response.json();
        
        // Atualizar a UI com base no resultado da validação
        updateValidationUI(result);
        
    } catch (error) {
        console.error('Erro de comunicação ao validar:', error);
        alert('Erro ao conectar com o servidor de validação.');
    }
}

function updateValidationUI(result){
    const barcodeResult = document.getElementById('barcodeText');
    
    // Limpar classes anteriores
    barcodeResult.classList.remove('barcode-valid', 'barcode-invalid');
    
    // Adiciona a classe de CSS baseada na resposta da sua Azure Function
    if (result.valido === true) {
        barcodeResult.classList.add('barcode-valid');
        alert("Sucesso: " + result.mensagem + " | Vencimento: " + result.vencimento);
    } else {
        barcodeResult.classList.add('barcode-invalid');
        alert("Erro: " + result.mensagem); 
    }
}