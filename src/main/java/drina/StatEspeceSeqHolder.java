package drina;

public final class StatEspeceSeqHolder implements org.omg.CORBA.portable.Streamable {
    public StatEspece[] value = null;

    public StatEspeceSeqHolder() { }

    public StatEspeceSeqHolder(StatEspece[] initialValue) { value = initialValue; }

    public void _read(org.omg.CORBA.portable.InputStream i) { value = StatEspeceSeqHelper.read(i); }

    public void _write(org.omg.CORBA.portable.OutputStream o) { StatEspeceSeqHelper.write(o, value); }

    public org.omg.CORBA.TypeCode _type() { return StatEspeceSeqHelper.type(); }
}
