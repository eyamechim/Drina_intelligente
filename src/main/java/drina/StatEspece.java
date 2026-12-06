package drina;

/** drina/StatEspece.java : equivalent du code genere par idlj (struct StatEspece). */
public final class StatEspece implements org.omg.CORBA.portable.IDLEntity {
    public String espece = null;
    public int nombre = (int) 0;

    public StatEspece() { }

    public StatEspece(String espece, int nombre) {
        this.espece = espece;
        this.nombre = nombre;
    }
}
