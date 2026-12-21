package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.PapelUsuario;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class PapelUsuarioConverter implements AttributeConverter<PapelUsuario, String> {

    @Override
    public String convertToDatabaseColumn(PapelUsuario attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public PapelUsuario convertToEntityAttribute(String dbData) {
        return dbData == null ? null : PapelUsuario.valueOf(dbData);
    }
}
