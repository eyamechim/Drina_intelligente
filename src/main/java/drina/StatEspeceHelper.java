package drina;

abstract public class StatEspeceHelper {
    private static String _id = "IDL:drina/StatEspece:1.0";

    public static void insert(org.omg.CORBA.Any a, StatEspece that) {
        org.omg.CORBA.portable.OutputStream out = a.create_output_stream();
        a.type(type());
        write(out, that);
        a.read_value(out.create_input_stream(), type());
    }

    public static StatEspece extract(org.omg.CORBA.Any a) { return read(a.create_input_stream()); }

    private static org.omg.CORBA.TypeCode __typeCode = null;
    private static boolean __active = false;

    synchronized public static org.omg.CORBA.TypeCode type() {
        if (__typeCode == null) {
            synchronized (org.omg.CORBA.TypeCode.class) {
                if (__typeCode == null) {
                    if (__active) {
                        throw new org.omg.CORBA.BAD_INV_ORDER();
                    }
                    __active = true;
                    org.omg.CORBA.StructMember[] _members0 = new org.omg.CORBA.StructMember[2];
                    org.omg.CORBA.TypeCode _tcOf_members0 = null;
                    _tcOf_members0 = org.omg.CORBA.ORB.init().create_string_tc(0);
                    _members0[0] = new org.omg.CORBA.StructMember("espece", _tcOf_members0, null);
                    _tcOf_members0 = org.omg.CORBA.ORB.init().get_primitive_tc(org.omg.CORBA.TCKind.tk_long);
                    _members0[1] = new org.omg.CORBA.StructMember("nombre", _tcOf_members0, null);
                    __typeCode = org.omg.CORBA.ORB.init().create_struct_tc(id(), "StatEspece", _members0);
                    __active = false;
                }
            }
        }
        return __typeCode;
    }

    public static String id() { return _id; }

    public static StatEspece read(org.omg.CORBA.portable.InputStream istream) {
        StatEspece value = new StatEspece();
        value.espece = istream.read_string();
        value.nombre = istream.read_long();
        return value;
    }

    public static void write(org.omg.CORBA.portable.OutputStream ostream, StatEspece value) {
        ostream.write_string(value.espece);
        ostream.write_long(value.nombre);
    }
}
