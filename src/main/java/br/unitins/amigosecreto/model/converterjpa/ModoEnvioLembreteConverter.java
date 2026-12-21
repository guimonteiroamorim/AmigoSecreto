package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.ModoEnvioLembrete;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class ModoEnvioLembreteConverter implements AttributeConverter<ModoEnvioLembrete, String> {

    @Override
    public String convertToDatabaseColumn(ModoEnvioLembrete attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public ModoEnvioLembrete convertToEntityAttribute(String dbData) {
        return dbData == null ? null : ModoEnvioLembrete.valueOf(dbData);
    }
}
