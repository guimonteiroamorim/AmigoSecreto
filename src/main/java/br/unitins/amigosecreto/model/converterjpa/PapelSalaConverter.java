package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.PapelSala;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class PapelSalaConverter implements AttributeConverter<PapelSala, String> {

    @Override
    public String convertToDatabaseColumn(PapelSala attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public PapelSala convertToEntityAttribute(String dbData) {
        return dbData == null ? null : PapelSala.valueOf(dbData);
    }
}
